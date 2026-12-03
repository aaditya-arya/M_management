import csv
import io
from datetime import date
from decimal import Decimal
from xml.sax.saxutils import escape
from sqlalchemy import select
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill
from reportlab.platypus import SimpleDocTemplate, Paragraph, Table, TableStyle, Spacer
from reportlab.lib import colors
from reportlab.lib.styles import getSampleStyleSheet
from .models import Journal, LedgerEntry, Application, Participant, IPO, Investment, Trade
from .ledger import money, fail


REPORT_ACCOUNTS = {
    'capital': {'capital', 'advances', 'bank'},
    'ipo': {'investments', 'gains', 'charges', 'receivables'},
    'participant': {'advances', 'payable', 'distributions'},
    'profit': {'gains', 'charges', 'distributions'},
    'settlement': {'payable', 'distributions'},
    'ledger': None,
}


def report(db, user, kind, fmt, start=None, end=None, participant_id=None, ipo_id=None, demo=False):
    if kind not in REPORT_ACCOUNTS:
        fail('Unknown report')
    if user.role == 'participant':
        if participant_id and participant_id != user.participant_id:
            fail('Access denied', 403)
        participant_id = user.participant_id
    if start and end and start > end:
        fail('Report date range is reversed')
    q = select(Journal).order_by(Journal.date, Journal.created_at)
    if participant_id:
        q = q.where(Journal.participant_id == participant_id)
    if start:
        q = q.where(Journal.date >= start)
    if end:
        q = q.where(Journal.date <= end)
    if ipo_id:
        q = q.where(Journal.application_id.in_(select(Application.id).where(Application.ipo_id == ipo_id)))
    people = {p.id: p.name for p in db.scalars(select(Participant))}
    apps = {a.id: a for a in db.scalars(select(Application))}
    ipos = {i.id: i.company for i in db.scalars(select(IPO))}
    header = ['Date', 'Transaction ID', 'Type', 'Person', 'IPO', 'Reference', 'Account', 'Debit INR', 'Credit INR']
    rows = []
    totals = {}
    acquisition = 0
    posted = list(db.scalars(q))
    def semantic_kind(j):
        original = db.get(Journal, j.reversal_of) if j.reversal_of else None
        return original.kind if original else j.kind
    for j in posted:
        app = apps.get(j.application_id)
        for e in db.scalars(select(LedgerEntry).where(LedgerEntry.journal_id == j.id)):
            totals[e.account_code] = totals.get(e.account_code, 0) + e.signed_paise
            if semantic_kind(j) == 'Allotment debit confirmed' and e.account_code == 'investments':
                acquisition += e.signed_paise
            if REPORT_ACCOUNTS[kind] is not None and e.account_code not in REPORT_ACCOUNTS[kind]:
                continue
            rows.append([str(j.date), j.id, j.kind, people.get(j.participant_id, 'Capital provider'),
                         ipos.get(app.ipo_id, '') if app else '', j.reference, e.account_code,
                         money(max(0, e.signed_paise)), money(max(0, -e.signed_paise))])
    selected_apps = [a for a in apps.values() if (not participant_id or a.participant_id == participant_id)
                     and (not ipo_id or a.ipo_id == ipo_id) and (not start or a.applied_date >= start)
                     and (not end or a.applied_date <= end)]
    selected_ids = {a.id for a in selected_apps}
    positions = list(db.scalars(select(Investment).where(Investment.application_id.in_(selected_ids), Investment.cancelled == False)))
    unrealized = sum(i.market_price_paise*i.remaining_qty-i.remaining_cost_paise for i in positions if i.market_price_paise is not None)
    realized = -totals.get('gains', 0)-totals.get('charges', 0)
    summary = [
        ['Capital contributed (period net)', money(-totals.get('capital', 0))],
        ['Administrator cash movement (period net)', money(totals.get('bank', 0))],
        ['Outstanding advances movement (period net)', money(totals.get('advances', 0))],
        ['Actual acquisition debits (period)', money(acquisition)],
        ['Investment cost movement (period net)', money(totals.get('investments', 0))],
        ['Sale receivables movement (period net)', money(totals.get('receivables', 0))],
        ['Realized net P&L (period)', money(realized)],
        ['Transaction charges (period)', money(totals.get('charges', 0))],
        ['Participant profit entitlement (period)', money(totals.get('distributions', 0))],
        ['Capital provider share (period)', money(realized-totals.get('distributions', 0))],
        ['Profit payable movement (period net)', money(-totals.get('payable', 0))],
        ['Profit paid (period)', money(sum(e.signed_paise for j in posted if semantic_kind(j) == 'Profit settlement recorded'
             for e in db.scalars(select(LedgerEntry).where(LedgerEntry.journal_id == j.id, LedgerEntry.account_code == 'payable'))))],
        ['Actual capital returned (period)', money(-sum(e.signed_paise for j in posted if semantic_kind(j) in ('Capital Returned', 'Unused Funds Returned')
             for e in db.scalars(select(LedgerEntry).where(LedgerEntry.journal_id == j.id, LedgerEntry.account_code == 'advances'))))],
        ['Applications registered (period)', str(len(selected_apps))],
        ['Verified allotments (applications registered in period)', str(sum(a.allotted_qty > 0 for a in selected_apps))],
        ['Bid amount (applications registered in period)', money(sum(a.amount_paise for a in selected_apps))],
        ['Allotment success ratio', f'{Decimal(sum(a.allotted_qty > 0 for a in selected_apps))*100/len(selected_apps):.2f}%' if selected_apps else 'N/A'],
        ['Current estimated unrealized P&L (export time, not historical)', money(unrealized)],
        ['Current unpriced positions (excluded from estimate)', str(sum(i.remaining_qty > 0 and i.market_price_paise is None for i in positions))],
    ]
    if user.role == 'participant':
        summary = summary[2:]
    title = f"IPO Ledger · {'DEMO DATA · ' if demo else ''}{kind.title()} report"
    def safe(value):
        return "'"+value if isinstance(value, str) and value.startswith(('=', '+', '-', '@', '\t', '\r')) else value
    rows = [[safe(c) for c in row] for row in rows]
    if fmt == 'csv':
        stream = io.StringIO()
        writer = csv.writer(stream)
        writer.writerow([title])
        writer.writerow(['Metric', 'INR / count'])
        writer.writerows(summary)
        writer.writerow([])
        writer.writerow(header)
        writer.writerows(rows)
        return stream.getvalue().encode('utf-8-sig'), 'text/csv'
    if fmt == 'xlsx':
        workbook = Workbook()
        sheet = workbook.active
        sheet.title = 'Ledger report'
        sheet.append([title])
        sheet.append(header)
        for row in rows:
            sheet.append(row)
        for c in sheet[2]:
            c.font = Font(color='FFFFFF', bold=True)
            c.fill = PatternFill('solid', fgColor='163D35')
        sheet.freeze_panes = 'A3'
        for column, width in zip('ABCDEFGHI', [14, 40, 30, 24, 28, 26, 20, 20, 20]):
            sheet.column_dimensions[column].width = width
        overview = workbook.create_sheet('Summary')
        overview.append([title])
        overview.append(['Metric', 'INR / count'])
        for item in summary:
            overview.append(item)
        overview.column_dimensions['A'].width = 78
        overview.column_dimensions['B'].width = 25
        output = io.BytesIO()
        workbook.save(output)
        return output.getvalue(), 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    if fmt != 'pdf':
        fail('Choose csv, xlsx or pdf')
    output = io.BytesIO()
    doc = SimpleDocTemplate(output, pagesize=(842, 595), rightMargin=24, leftMargin=24)
    styles = getSampleStyleSheet()
    small = styles['BodyText']
    small.fontSize, small.leading = 7, 9
    # Use bounded, escaped Paragraphs for user-provided text, repeat headings across pages.
    pdf_rows = [[Paragraph(escape(str(c)), small) for c in header]]
    pdf_rows += [[Paragraph(escape(str(c)), small) for c in row] for row in rows]
    table = Table(pdf_rows, colWidths=[48, 110, 100, 80, 85, 80, 65, 60, 60], repeatRows=1)
    table.setStyle(TableStyle([('BACKGROUND', (0, 0), (-1, 0), colors.HexColor('#dae7e0')),
                               ('VALIGN', (0, 0), (-1, -1), 'TOP'),
                               ('LINEBELOW', (0, 0), (-1, -1), .25, colors.HexColor('#dce2df')),
                               ('BOTTOMPADDING', (0, 0), (-1, -1), 6)]))
    summary_table = Table([[Paragraph(escape(str(c)), small) for c in row] for row in summary], colWidths=[600, 175])
    summary_table.setStyle(TableStyle([('VALIGN', (0, 0), (-1, -1), 'TOP'), ('BOTTOMPADDING', (0, 0), (-1, -1), 5)]))
    doc.build([Paragraph(escape(title), styles['Title']),
               Paragraph('Amounts in INR. Generated from posted journal lines; reported mandate blocks are excluded.', styles['BodyText']),
               Spacer(1, 14), summary_table, Spacer(1, 20), table])
    return output.getvalue(), 'application/pdf'
