import { decimal, minor } from './api.ts';
import type { Row, Snapshot } from './api.ts';

export type LedgerFilters = { query: string; participant: string; ipo: string; account: string; kind: string; start: string; end: string; direction: string };
export const emptyLedgerFilters: LedgerFilters = { query: '', participant: '', ipo: '', account: '', kind: '', start: '', end: '', direction: '' };
export const accountNames: Record<string, string> = { bank: 'Administrator cash', capital: 'Capital contributions', advances: 'Participant advances', investments: 'Share acquisition cost', receivables: 'Sale receivables', gains: 'Realized gains / losses', charges: 'Transaction charges', payable: 'Participant profit payable', distributions: 'Profit allocations', suspense: 'Awaiting reconciliation' };

export function cashMovement(journal: Row): bigint {
  return (journal.lines as Row[]).filter(line => line.account_code === 'bank').reduce((total, line) => total + minor(line.signed), 0n);
}

export function filterJournals(data: Snapshot, filters: LedgerFilters): Row[] {
  const query = filters.query.trim().toLowerCase();
  return data.journals.filter(journal => {
    const application = data.applications.find(app => app.id === journal.application_id);
    const person = data.people.find(person => person.id === journal.participant_id);
    const ipo = data.ipos.find(ipo => ipo.id === application?.ipo_id);
    const movement = cashMovement(journal);
    const text = [journal.kind, journal.reference, journal.id, journal.amount, person?.name, ipo?.company, application?.reference,
      ...journal.lines.map((line: Row) => accountNames[line.account_code] || line.account_code)].join(' ').toLowerCase();
    return (!query || text.includes(query)) && (!filters.participant || journal.participant_id === filters.participant)
      && (!filters.ipo || application?.ipo_id === filters.ipo) && (!filters.kind || journal.kind === filters.kind)
      && (!filters.account || journal.lines.some((line: Row) => line.account_code === filters.account))
      && (!filters.start || journal.date >= filters.start) && (!filters.end || journal.date <= filters.end)
      && (!filters.direction || (filters.direction === 'in' ? movement > 0n : filters.direction === 'out' ? movement < 0n : movement === 0n));
  });
}

export function ledgerSummary(journals: Row[]) {
  let inflow = 0n, outflow = 0n, debit = 0n, credit = 0n;
  for (const journal of journals) {
    const movement = cashMovement(journal);
    if (movement > 0n) inflow += movement; else outflow -= movement;
    for (const line of journal.lines) { const amount = minor(line.signed); if (amount > 0n) debit += amount; else credit -= amount; }
  }
  return { inflow: decimal(inflow), outflow: decimal(outflow), net: decimal(inflow - outflow), debit: decimal(debit), credit: decimal(credit), balanced: debit === credit };
}

export function runningCashBalances(journals: Row[]): Map<string, string> {
  const balances = new Map<string, string>();
  let amount = 0n;
  const ordered = [...journals].sort((a, b) => a.date.localeCompare(b.date) || a.created_at.localeCompare(b.created_at) || a.id.localeCompare(b.id));
  for (const journal of ordered) { amount += cashMovement(journal); balances.set(journal.id, decimal(amount)); }
  return balances;
}

export function monthlyCashFlow(journals: Row[]): Row[] {
  const months = new Map<string, { inflow: bigint; outflow: bigint }>();
  for (const journal of journals) {
    const key = journal.date.slice(0, 7);
    const bucket = months.get(key) || { inflow: 0n, outflow: 0n };
    const amount = cashMovement(journal);
    if (amount > 0n) bucket.inflow += amount; else bucket.outflow -= amount;
    months.set(key, bucket);
  }
  return [...months.entries()].sort(([a], [b]) => a.localeCompare(b)).map(([month, values]) => ({ month, inflow: decimal(values.inflow), outflow: decimal(values.outflow) }));
}
