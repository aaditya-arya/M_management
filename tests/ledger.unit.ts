import { test } from 'node:test';
import assert from 'node:assert/strict';
import { emptyLedgerFilters, filterJournals, ledgerSummary, monthlyCashFlow, runningCashBalances } from '../web/ledgerModel.ts';
import type { Snapshot } from '../web/api.ts';

const journal = (id: string, kind: string, lines: [string, string][], participant_id: string | null = null, application_id: string | null = null) => ({
  id, kind, reference: `REF-${id}`, date: '2026-01-10', created_at: `2026-01-10T10:00:0${id}Z`, participant_id, application_id,
  lines: lines.map(([account_code, signed], index) => ({ id: `${id}-${index}`, account_code, signed })),
});
const journals = [journal('1', 'Opening Capital', [['bank', '1000.10'], ['capital', '-1000.10']]),
  journal('2', 'Advance to Participant', [['advances', '200.05'], ['bank', '-200.05']], 'priya', 'app-1'),
  journal('3', 'Allotment debit confirmed', [['investments', '100.01'], ['advances', '-100.01']], 'priya', 'app-1'),
  journal('4', 'Correction / reversal', [['bank', '200.05'], ['advances', '-200.05']], 'priya', 'app-1')];
const data = { journals, people: [{ id: 'priya', name: 'Priya Sharma' }], applications: [{ id: 'app-1', ipo_id: 'ipo-1', reference: 'APP-PR-01' }], ipos: [{ id: 'ipo-1', company: 'Example Technologies' }] } as Snapshot;

test('cash summaries exclude noncash acquisition entries and preserve every paise', () => {
  assert.deepEqual(ledgerSummary(journals), { inflow: '1200.15', outflow: '200.05', net: '1000.10', debit: '1500.21', credit: '1500.21', balanced: true });
  assert.equal(ledgerSummary([journals[2]]).net, '0.00');
});
test('cash direction, exact account, person and IPO filters compose', () => {
  assert.deepEqual(filterJournals(data, { ...emptyLedgerFilters, direction: 'none', participant: 'priya', ipo: 'ipo-1', account: 'investments' }).map(row => row.id), ['3']);
  assert.deepEqual(filterJournals(data, { ...emptyLedgerFilters, direction: 'out' }).map(row => row.id), ['2']);
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, participant: 'someone-else' }).length, 0);
});
test('human-readable search resolves linked people, IPOs, source and account names', () => {
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, query: 'priya' }).length, 3);
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, query: 'example technologies', kind: 'Allotment debit confirmed' }).length, 1);
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, query: 'share acquisition cost' })[0].id, '3');
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, query: 'REF-1' }).length, 1);
});
test('date boundaries are inclusive and do not silently change running cash balances', () => {
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, start: '2026-01-10', end: '2026-01-10' }).length, 4);
  assert.equal(filterJournals(data, { ...emptyLedgerFilters, start: '2026-01-11' }).length, 0);
  const balances = runningCashBalances([...journals].reverse());
  assert.equal(balances.get('1'), '1000.10');
  assert.equal(balances.get('2'), '800.05');
  assert.equal(balances.get('3'), '800.05');
  assert.equal(balances.get('4'), '1000.10');
});
test('monthly plotting buckets originate from exact posted cash lines', () => {
  assert.deepEqual(monthlyCashFlow(journals), [{ month: '2026-01', inflow: '1200.15', outflow: '200.05' }]);
  assert.deepEqual(monthlyCashFlow([]), []);
});
test('an unbalanced view is disclosed rather than labelled verified', () => {
  const broken = journal('5', 'Incomplete import', [['bank', '10.01'], ['capital', '-10.00']]);
  assert.equal(ledgerSummary([broken]).balanced, false);
});
