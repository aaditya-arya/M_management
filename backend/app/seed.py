"""Explicit fictional demo fixtures, isolated from production mode/database."""
import os
from datetime import date, timedelta
from zoneinfo import ZoneInfo
from datetime import datetime
from sqlalchemy import select
from .models import (SessionLocal, User, Participant, IPO, Application, CapitalAccount,
                     Notification, now)
from .security import hash_password
from .password_policy import MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH
from . import ledger, schemas as S


def bootstrap(demo):
    with SessionLocal.begin() as db:
        if db.scalar(select(User)):
            # A demo database must never be used when switching into production.
            existing_demo = db.scalar(select(User).where(User.email == 'admin@ipoledger.demo'))
            if not demo and existing_demo:
                raise RuntimeError('Demo database detected. Use a separate empty production DATABASE_URL.')
            if demo and not existing_demo:
                raise RuntimeError('Production database detected. Disable DEMO_MODE for this database.')
            return
        email = 'admin@ipoledger.demo' if demo else os.getenv('ADMIN_EMAIL')
        password = 'LedgerDemo!2026' if demo else os.getenv('ADMIN_PASSWORD')
        if not email or not password or not MIN_PASSWORD_LENGTH <= len(password) <= MAX_PASSWORD_LENGTH:
            raise RuntimeError(f'Set ADMIN_EMAIL and ADMIN_PASSWORD ({MIN_PASSWORD_LENGTH}-{MAX_PASSWORD_LENGTH} characters) for first production startup')
        admin = User(name='Arjun Mehta' if demo else os.getenv('ADMIN_NAME', 'Administrator'),
                     email=email.strip().lower(), password_hash=hash_password(password), role='admin')
        db.add(admin)
        db.flush()
        db.add(CapitalAccount(label='Capital provider INR bank', owner_user_id=admin.id))
        if not demo:
            return
        today = datetime.now(ZoneInfo('Asia/Kolkata')).date()
        people = []
        for name in ['Priya Sharma', 'Rahul Mehta', 'Neha Patel', 'Vikram Shah', 'Ananya Mehta']:
            p = Participant(name=name, notes='Fictional demonstration participant; no real financial records.')
            db.add(p)
            db.flush()
            db.add(CapitalAccount(label=f'{name} advance account', participant_id=p.id))
            people.append(p)
        db.add(User(name=people[0].name, email='priya@ipoledger.demo', password_hash=hash_password('Participant!2026'),
                    role='participant', participant_id=people[0].id))
        def base(d, ref):
            return {'date': d, 'reference': ref, 'idempotency_key': 'demo-fixture-'+ref}
        ledger.capital(db, admin, S.CapitalInput(**base(today-timedelta(days=190), 'CAP-001'), kind='Opening Capital', amount='2500000'))
        for i, p in enumerate(people):
            ledger.capital(db, admin, S.CapitalInput(**base(today-timedelta(days=180), f'ADV-{i+1:03}'),
                          kind='Advance to Participant', amount='180000', participant_id=p.id))
        fixtures = [('Aster Technologies', 'AT', 210, 60, 165), ('Meridian Energy', 'ME', 365, 40, 135),
                    ('Cedar Healthcare', 'CH', 480, 30, 100), ('Northstar Logistics', 'NL', 185, 80, 70),
                    ('Verve Consumer', 'VC', 290, 50, 30), ('Solara Industries', 'SI', 425, 35, 10)]
        for index, (company, symbol, price, lot, age) in enumerate(fixtures):
            opening = today-timedelta(days=age)
            ipo = IPO(company=company, symbol=symbol, category='Mainboard', open_date=opening,
                      close_date=opening+timedelta(days=3), allotment_date=opening+timedelta(days=5),
                      listing_date=opening+timedelta(days=8), price_paise=price*100,
                      price_low_paise=(price-10)*100, lot_size=lot, status='Listed',
                      registrar='Demo registrar', notes='FICTIONAL DEMO ISSUE. Manually entered fixture, not market data.')
            db.add(ipo)
            db.flush()
            for n in range(2):
                p = people[(index+n) % len(people)]
                a = ledger.application(db, admin, S.ApplicationInput(ipo_id=ipo.id, participant_id=p.id,
                    holder_id=p.id, beneficial_owner_id=p.id, reference=f'DEMO-{index+1:02}-{n+1}',
                    applied_date=opening+timedelta(days=1), lots=2, bid=str(price), participant_bps=4000 if n == 0 else 3000,
                    owner_bps=6000 if n == 0 else 7000, loss_participant_bps=0,
                    agreement_reference='DEMO-PROFIT-AGREEMENT', loss_reference='DEMO-OWNER-ACCEPTS-LOSS', effective_date=opening))
                a.compliance_status, a.compliance_reference, a.compliance_date = 'Approved', 'DEMO REVIEW ONLY; not a professional approval', opening
                a.status, a.block_confirmed, a.mandate_status = 'Allotment Pending', True, 'Confirmed'
                a.blocked_paise = a.amount_paise
                if index == 5 and n == 1:
                    continue
                if index == 3 and n == 1:
                    a.status, a.unblocked, a.unblock_date, a.blocked_paise = 'Not Allotted', True, opening+timedelta(days=6), 0
                    continue
                investment = ledger.allot(db, admin, a.id, S.AllotmentInput(**base(opening+timedelta(days=5), f'ALLOT-{index}-{n}'),
                               quantity=lot, actual_debit=str(price*lot), confirmed=True))
                a.unblocked, a.unblock_date, a.blocked_paise = True, opening+timedelta(days=6), 0
                investment.market_price_paise, investment.price_at = (price+35)*100, now()-timedelta(hours=2)
                if index < 5:
                    quantity = lot if index < 3 else lot//2
                    sale_price = price + [82, 104, -18, 66, 48][index]
                    trade = ledger.sell(db, admin, S.SaleInput(**base(opening+timedelta(days=8), f'SALE-{index}-{n}'),
                               application_id=a.id, quantity=quantity, price=str(sale_price), charges='65.50'))
                    if index < 4:
                        ledger.sale_receipt(db, admin, trade.id, S.ReceiptInput(**base(opening+timedelta(days=9), f'RECEIPT-{index}-{n}'), confirmed=True))
                    if index in (0, 1):
                        payable = -ledger.balance(db, 'payable', p.id, a.id)
                        if payable > 0:
                            ledger.settle(db, admin, S.SettlementInput(**base(opening+timedelta(days=10), f'SETTLE-{index}-{n}'),
                                          application_id=a.id, amount=ledger.money(payable//2), confirmed=True))
        for name, symbol, price, lot, offset, status in [('Evergreen Digital', 'ED', 320, 45, -1, 'Open'),
                ('Atlas Precision', 'AP', 545, 27, 3, 'Upcoming'), ('Bloom Foods', 'BF', 175, 80, 6, 'Upcoming')]:
            ipo = IPO(company=name, symbol=symbol, category='Mainboard', open_date=today+timedelta(days=offset),
                      close_date=today+timedelta(days=offset+3), allotment_date=today+timedelta(days=offset+5),
                      listing_date=today+timedelta(days=offset+8), price_paise=price*100, price_low_paise=(price-10)*100,
                      lot_size=lot, status=status, registrar='Demo registrar', notes='FICTIONAL DEMO ISSUE. Not live market information.')
            db.add(ipo)
            db.flush()
            if status == 'Open':
                for idx in range(2):
                    p = people[idx]
                    a = ledger.application(db, admin, S.ApplicationInput(ipo_id=ipo.id, participant_id=p.id, holder_id=p.id,
                        beneficial_owner_id=p.id, reference=f'DRAFT-{idx+1}', applied_date=today, lots=1, bid=str(price),
                        agreement_reference='DEMO-PROFIT', loss_reference='DEMO-OWNER-LOSS', effective_date=today))
                    if idx == 0:
                        a.compliance_status, a.compliance_reference, a.compliance_date = 'Approved', 'DEMO REVIEW ONLY', today
                        a.status, a.block_confirmed, a.blocked_paise = 'Block Confirmed', True, a.amount_paise
            db.add(Notification(title=f'{name} · {"closing" if status == "Open" else "opening"} reminder (demo)',
                                due_date=ipo.close_date if status == 'Open' else ipo.open_date))
        ledger.capital(db, admin, S.CapitalInput(**base(today-timedelta(days=2), 'RETURN-001'),
                      kind='Unused Funds Returned', amount='50000', participant_id=people[0].id))
