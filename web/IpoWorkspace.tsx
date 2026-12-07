import { useState } from 'react';
import { Plus, LoaderCircle, ArrowLeftRight, CheckCircle2, Lock, Unlock, CircleAlert } from 'lucide-react';
import { api, today, dateLabel, inr, timesMoney, sumMoney, minor, decimal } from './api';
import type { Row, Snapshot } from './api';
import { Dialog } from './forms';
import { EditableDate } from './EditableDate';
import { BatchTransferDialog } from './BatchTransfer';
import './ipo-workspace.css';

const waiting = ['Draft', 'Submitted', 'Mandate Pending', 'Block Confirmed', 'Allotment Pending'];
const final = ['Not Allotted', 'Rejected', 'Allotted', 'Partially Sold', 'Fully Sold'];
type Props = { data: Snapshot; initialIpo?: string; onSaved: () => Promise<void>; onOpen: (kind: string, record: Row) => void; onAction: (kind: string, record?: Row) => void };
type Operation = { action: 'not_allotted' | 'block' | 'unblock'; ids: string[] };

export function IpoWorkspace({ data, initialIpo, onSaved, onOpen, onAction }: Props) {
  const [ipoId, setIpoId] = useState(initialIpo || data.ipos[0]?.id || '');
  const [selected, setSelected] = useState<string[]>([]);
  const [adding, setAdding] = useState(false);
  const [transfer, setTransfer] = useState(false);
  const [checklistApp, setChecklistApp] = useState<Row | null>(null);
  const [operation, setOperation] = useState<Operation | null>(null);
  const [syncingStatus, setSyncingStatus] = useState(false);
  const [syncError, setSyncError] = useState('');

  const ipo = data.ipos.find(i => i.id === ipoId);
  const apps = data.applications.filter(a => a.ipo_id === ipoId);
  const pending = apps.filter(a => waiting.includes(a.status));
  const chosen = apps.filter(a => selected.includes(a.id));
  const scope = chosen.length ? chosen : apps;
  const noShares = chosen.filter(a => waiting.includes(a.status));
  const unblockedCandidates = scope.filter(a => !a.block_confirmed && !a.unblocked && a.allotted_qty === 0 && a.status !== 'Reconciled');
  const releases = scope.filter(a => !a.unblocked && (['Not Allotted', 'Rejected'].includes(a.status) || (a.block_confirmed && ['Allotted', 'Partially Sold', 'Fully Sold'].includes(a.status))));

  const appliedTotal = sumMoney(apps, 'amount');
  const blockedApps = apps.filter(a => a.block_confirmed && !a.unblocked);
  const blockedTotal = sumMoney(blockedApps, 'blocked');
  const unblockedApps = apps.filter(a => a.unblocked);
  const unblockedTotal = sumMoney(unblockedApps, 'amount');
  const allottedApps = apps.filter(a => a.allotted_qty > 0);
  const allottedTotal = sumMoney(allottedApps, 'debit');
  const unconfirmedCount = apps.filter(a => !a.block_confirmed && !a.unblocked && a.allotted_qty === 0 && a.status !== 'Reconciled').length;
  const totalLots = apps.reduce((sum, a) => sum + Number(a.lots || 0), 0);
  const uniformCandidateAmount = unblockedCandidates.length > 0 && unblockedCandidates.every(a => a.amount === unblockedCandidates[0].amount)
    ? unblockedCandidates[0].amount : null;

  const person = (id: string) => data.people.find(p => p.id === id)?.name || 'Applicant';

  const canSyncIpoStatus = Boolean(ipo && apps.length > 0 && pending.length === 0 && ['Upcoming', 'Open', 'Closed', 'Allotment Pending'].includes(ipo.status));
  const targetIpoStatus = allottedApps.length > 0 ? 'Allotted' : 'Completed';

  async function syncIpoStatus() {
    if (!ipo || syncingStatus) return;
    setSyncingStatus(true);
    setSyncError('');
    try {
      await api(`/ipos/${ipo.id}`, {
        company: ipo.company,
        category: ipo.category,
        open_date: ipo.open_date,
        close_date: ipo.close_date,
        allotment_date: ipo.allotment_date,
        listing_date: ipo.listing_date,
        price: String(ipo.price),
        price_low: String(ipo.price_low),
        lot_size: Number(ipo.lot_size),
        status: targetIpoStatus,
        registrar: ipo.registrar || '',
        official_url: ipo.official_url || '',
        notes: ipo.notes || '',
      }, 'PATCH');
      await onSaved();
    } catch (err) {
      setSyncError((err as Error).message);
    } finally {
      setSyncingStatus(false);
    }
  }

  function blockChip(a: Row) {
    if (a.allotted_qty > 0) return { label: `${inr(a.debit)} debited`, tone: 'good' };
    if (a.unblocked) return { label: 'Unblocked', tone: 'neutral' };
    if (a.block_confirmed) return { label: `${inr(a.blocked)} blocked`, tone: 'active' };
    return { label: 'Block not marked', tone: 'warn' };
  }

  function outcomeLabel(a: Row) {
    if (a.allotted_qty > 0) return `Got ${a.allotted_qty} shares`;
    if (a.status === 'Draft' || a.status === 'Submitted' || a.status === 'Mandate Pending') return 'Waiting for result';
    if (a.status === 'Block Confirmed' || a.status === 'Allotment Pending') return 'Awaiting allotment';
    return a.status;
  }

  if (!ipo) return <section className="ipo-workspace panel"><h2>Start with an IPO</h2><button className="button primary" onClick={() => onAction('ipo')}>Add an IPO</button></section>;

  return <section className="ipo-workspace panel" aria-label="IPO applicants and results">
    <div className="ipo-workspace-heading">
      <label>Choose IPO<select value={ipoId} onChange={event => { setIpoId(event.target.value); setSelected([]); setSyncError(''); }}>{data.ipos.map(i => <option key={i.id} value={i.id}>{i.company}</option>)}</select></label>
      <div className="ipo-heading-buttons">
        <button className="button secondary" onClick={() => setTransfer(true)}><ArrowLeftRight size={16} />Send / return money</button>
        <button className="button primary" onClick={() => setAdding(true)}><Plus size={17} />Add applicants</button>
      </div>
    </div>

    {apps.length > 0 && (
      <div className="ipo-money-strip" aria-label="IPO money summary">
        <div>
          <small>Applied total</small>
          <strong>{inr(appliedTotal)}</strong>
          <span>{apps.length} {apps.length === 1 ? 'person' : 'people'} · {totalLots} {totalLots === 1 ? 'lot' : 'lots'}</span>
        </div>
        <div>
          <small>Blocked in bank</small>
          <strong>{inr(blockedTotal)}</strong>
          <span>{blockedApps.length > 0 ? `${blockedApps.length} ${blockedApps.length === 1 ? 'mandate' : 'mandates'} active` : unconfirmedCount > 0 ? `${unconfirmedCount} not marked yet` : '0 active'}</span>
        </div>
        <div>
          <small>Unblocked</small>
          <strong>{inr(unblockedTotal)}</strong>
          <span>{unblockedApps.length} released</span>
        </div>
        <div>
          <small>Allotted</small>
          <strong>{inr(allottedTotal)}</strong>
          <span>{allottedApps.length} got shares</span>
        </div>
      </div>
    )}

    <div className="ipo-workspace-counts">
      <span><strong>{apps.length}</strong> applied</span>
      <span><strong>{allottedApps.length}</strong> got shares</span>
      <span><strong>{apps.filter(a => a.status === 'Not Allotted').length}</strong> not allotted</span>
      <span><strong>{pending.length}</strong> awaiting result</span>
    </div>

    {canSyncIpoStatus && (
      <div className="ipo-status-hint" role="status">
        <span>All results recorded · IPO status is still <strong>{ipo.status}</strong></span>
        <button type="button" className="button secondary" disabled={syncingStatus} onClick={syncIpoStatus}>
          {syncingStatus ? <LoaderCircle size={15} className="spin" /> : <CheckCircle2 size={15} />}
          Mark {targetIpoStatus}
        </button>
      </div>
    )}
    {syncError && <div className="error" role="alert">{syncError}</div>}

    {apps.length ? <>
      <div className="ipo-group-actions">
        <label className="ipo-check">
          <input type="checkbox" aria-label="Select all applicants" checked={apps.length > 0 && chosen.length === apps.length} onChange={event => setSelected(event.target.checked ? apps.map(a => a.id) : [])} />
          {chosen.length ? `${chosen.length} selected` : 'Select applicants'}
        </label>
        <div>
          <button className="button secondary" disabled={!pending.length} onClick={() => setOperation({ action: 'not_allotted', ids: pending.map(a => a.id) })}>Nobody allotted</button>
          {!!noShares.length && <button className="button secondary" onClick={() => setOperation({ action: 'not_allotted', ids: noShares.map(a => a.id) })}>Not allotted ({noShares.length})</button>}
          {!!unblockedCandidates.length && (
            <button className="button secondary" onClick={() => setOperation({ action: 'block', ids: unblockedCandidates.map(a => a.id) })}>
              <Lock size={15} />
              {uniformCandidateAmount ? `Mark ${inr(uniformCandidateAmount)} blocked (${unblockedCandidates.length})` : `Mark blocked (${unblockedCandidates.length})`}
            </button>
          )}
          {!!releases.length && (
            <button className="button secondary" onClick={() => setOperation({ action: 'unblock', ids: releases.map(a => a.id) })}>
              <Unlock size={15} />
              Money unblocked ({releases.length})
            </button>
          )}
        </div>
      </div>
      {!pending.length && (
        <p className="ipo-all-done-note">
          All outcomes recorded.{unblockedCandidates.length > 0 ? ' Mark the blocked mandate amounts or confirm unblocks above.' : releases.length > 0 ? ' Confirm bank unblocks above when released.' : ''}
        </p>
      )}
      <div className="ipo-applicants">{apps.map(a => {
        const chip = blockChip(a);
        const readyForAllotment = a.compliance_status === 'Approved' && ['Block Confirmed', 'Allotment Pending'].includes(a.status);
        return <div className="ipo-applicant" key={a.id}>
          <label className="ipo-check">
            <input type="checkbox" aria-label={`Select ${person(a.participant_id)}`} checked={selected.includes(a.id)} onChange={event => setSelected(event.target.checked ? [...selected, a.id] : selected.filter(id => id !== a.id))} />
            <strong>{person(a.participant_id)}</strong>
          </label>
          <span>{a.lots} {a.lots === 1 ? 'lot' : 'lots'} · {inr(a.amount)}</span>
          <span className="ipo-result">
            {outcomeLabel(a)}
            <small className={`block-chip ${chip.tone}`}>{chip.label}</small>
          </span>
          <div className="ipo-row-actions">
            {waiting.includes(a.status) && (
              <button className="text-button" onClick={() => readyForAllotment ? onAction('allotment', a) : setChecklistApp(a)}>Got shares</button>
            )}
            <button className="text-button" onClick={() => onOpen('application', a)}>Details</button>
          </div>
        </div>;
      })}</div>
    </> : <p className="muted">Choose the people who applied. Enter their shared details once.</p>}

    {adding && <AddApplicants key={ipo.id} ipo={ipo} data={data} onClose={() => setAdding(false)} onSaved={onSaved} onIndividual={() => { setAdding(false); onAction('application', { ipo_id: ipo.id }); }} />}
    {operation && <GroupUpdate key={operation.action + operation.ids.join(',')} operation={operation} ipo={ipo} apps={apps.filter(a => operation.ids.includes(a.id))} person={person} onClose={() => setOperation(null)} onSaved={async () => { await onSaved(); setSelected([]); }} />}
    {transfer && <BatchTransferDialog data={data} ipo={ipo} onClose={() => setTransfer(false)} onSaved={onSaved} />}
    {checklistApp && <AllotmentChecklist app={checklistApp} ipo={ipo} data={data} onClose={() => setChecklistApp(null)} onAction={onAction} onSaved={onSaved} />}
  </section>;
}

function AllotmentChecklist({ app, ipo, data, onClose, onAction, onSaved }: { app: Row; ipo: Row; data: Snapshot; onClose: () => void; onAction: (kind: string, record?: Row) => void; onSaved: () => Promise<void> }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const participant = data.people.find(p => p.id === app.participant_id);
  const reviewed = app.compliance_status === 'Approved';
  const blocked = Boolean(app.block_confirmed) && ['Block Confirmed', 'Allotment Pending'].includes(app.status);
  const hasAdvance = minor(participant?.outstanding) >= minor(app.amount);

  async function quickBlock() {
    setBusy(true);
    setError('');
    try {
      if (!app.block_confirmed) {
        await api('/application-groups/update', {
          request_id: crypto.randomUUID(),
          ipo_id: ipo.id,
          application_ids: [app.id],
          action: 'block',
          date: today(),
          confirmed: true,
        });
      } else {
        await api(`/applications/${app.id}/status`, {
          status: 'Block Confirmed',
          block_amount: String(app.amount),
          reference: `BLOCK-${app.reference}`,
        });
      }
      await onSaved();
      onClose();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return <Dialog title="Before recording shares" subtitle={`${ipo.company} · ${participant?.name || 'Applicant'} · ${inr(app.amount)}`} onClose={onClose} dismissible={!busy}>
    <div className="ipo-group-body">
      <p className="muted">Recording an allotment debit requires an approved review, a confirmed bank block, and enough outstanding advance for the share cost.</p>
      <ul className="checklist-steps">
        <li className={reviewed ? 'done' : ''}>
          <div>
            <strong>1. Professional review</strong>
            <small>{reviewed ? `Approved (${app.compliance_reference || 'Recorded'})` : 'Required before financial posting'}</small>
          </div>
          {!reviewed && <button type="button" className="button secondary" onClick={() => { onClose(); onAction('review', app); }}>Record review</button>}
        </li>
        <li className={blocked ? 'done' : ''}>
          <div>
            <strong>2. Bank mandate block ({inr(app.amount)})</strong>
            <small>{blocked ? 'Block confirmed' : 'Confirm the mandate block matches the bid'}</small>
          </div>
          {!blocked && (
            <button type="button" className="button secondary" disabled={busy || !reviewed} onClick={quickBlock}>
              {busy ? 'Saving…' : `Confirm ${inr(app.amount)} block`}
            </button>
          )}
        </li>
        <li className={hasAdvance ? 'done' : ''}>
          <div>
            <strong>3. Participant advance</strong>
            <small>Outstanding: {inr(participant?.outstanding || '0')} · Needed: up to {inr(app.amount)}</small>
          </div>
          {!hasAdvance && (
            <button type="button" className="button secondary" onClick={() => { onClose(); onAction('capital', { kind: 'Advance to Participant', participant_id: app.participant_id, application_id: app.id }); }}>
              Send advance
            </button>
          )}
        </li>
      </ul>
      {error && <div className="error" role="alert"><CircleAlert size={16} />{error}</div>}
    </div>
    <footer className="checklist-footer">
      <button type="button" className="button secondary" onClick={onClose}>Close</button>
      <button type="button" className="button primary" disabled={!reviewed || !blocked} onClick={() => { onClose(); onAction('allotment', app); }}>Continue to Got shares</button>
    </footer>
  </Dialog>;
}

function AddApplicants({ ipo, data, onClose, onSaved, onIndividual }: { ipo: Row; data: Snapshot; onClose: () => void; onSaved: () => Promise<void>; onIndividual: () => void }) {
  const available = data.people.filter(p => p.status === 'Active' && !data.applications.some(a => a.ipo_id === ipo.id && a.participant_id === p.id));
  const [ids, setIds] = useState<string[]>([]), [lots, setLots] = useState('1'), [bid, setBid] = useState(String(ipo.price));
  const [applied, setApplied] = useState(today() < ipo.open_date ? ipo.open_date : today() > ipo.close_date ? ipo.close_date : today());
  const [blockConfirmed, setBlockConfirmed] = useState(false);
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [requestId] = useState(() => crypto.randomUUID());
  const validLots = Number.isSafeInteger(Number(lots)) && Number(lots) > 0;
  const perPerson = validLots ? timesMoney(bid, Number(lots) * ipo.lot_size) : null;
  const totalAmount = perPerson !== null && ids.length ? decimal(minor(perPerson) * BigInt(ids.length)) : null;

  async function save(event: React.FormEvent) {
    event.preventDefault(); if (busy || !ids.length) return;
    setBusy(true); setError('');
    try {
      await api('/application-groups/register', {
        request_id: requestId,
        applications: ids.map(id => ({
          ipo_id: ipo.id,
          participant_id: id,
          holder_id: id,
          beneficial_owner_id: id,
          applied_date: applied,
          lots: Number(lots),
          bid,
          ...(blockConfirmed ? { block_confirmed: true } : {}),
        })),
      });
      await onSaved(); onClose();
    } catch (err) { setError((err as Error).message); } finally { setBusy(false); }
  }
  return <Dialog title="Who applied?" subtitle={ipo.company} onClose={onClose} dismissible={!busy}>
    <form className="entry-form ipo-group-form" onSubmit={save} aria-busy={busy}><div className="ipo-group-body"><fieldset disabled={busy}>
      {available.length ? <><div className="ipo-picker-heading"><span>Choose applicants</span><button type="button" className="text-button" onClick={() => setIds(ids.length === available.length ? [] : available.map(p => p.id))}>{ids.length === available.length ? 'Clear selection' : 'Select everyone'}</button></div><div className="ipo-people-picker">{available.map(p => <label className="ipo-check" key={p.id}><input type="checkbox" checked={ids.includes(p.id)} onChange={event => setIds(event.target.checked ? [...ids, p.id] : ids.filter(id => id !== p.id))} />{p.name}</label>)}</div></> : <p>Everyone active already has an application here, or no participants have been added.</p>}
      <div className="form-fields"><label>Lots per person<input type="number" min="1" step="1" required value={lots} onChange={e => setLots(e.target.value)} /></label><label>Price per share (₹)<input type="number" min={ipo.price_low} max={ipo.price} step="0.01" required value={bid} onChange={e => setBid(e.target.value)} /></label></div>
      <p className="ipo-entry-total">{perPerson !== null ? inr(perPerson, 2) : '—'} per person · {ids.length} selected{totalAmount !== null ? ` · ${inr(totalAmount, 2)} total` : ''}</p>
      <label className="ipo-check ipo-confirm">
        <input type="checkbox" checked={blockConfirmed} onChange={e => setBlockConfirmed(e.target.checked)} />
        UPI / ASBA mandate already blocked ({perPerson !== null ? inr(perPerson) : '₹0'} per person)
      </label>
      <details className="form-more"><summary>Applied on {dateLabel(applied)} · change date</summary><div className="form-fields"><label>Applied on<EditableDate name="applied_date" label="Applied on" value={applied} disabled={busy} onChange={setApplied} /></label></div></details>
      <details className="form-more"><summary>Different account details</summary><button type="button" className="text-button" onClick={onIndividual}>Add one applicant with separate account details</button></details>
    </fieldset>{error && <div className="error" role="alert">{error}</div>}</div>
      <footer><span>Choose people, then save</span><button type="button" className="button secondary" disabled={busy} onClick={onClose}>Cancel</button><button className="button primary" disabled={busy || !ids.length}>{busy ? <LoaderCircle size={16} className="spin" /> : null}{busy ? 'Saving…' : `Add ${ids.length || ''} applicant${ids.length === 1 ? '' : 's'}`}</button></footer>
    </form>
  </Dialog>;
}

function GroupUpdate({ operation, ipo, apps, person, onClose, onSaved }: { operation: Operation; ipo: Row; apps: Row[]; person: (id: string) => string; onClose: () => void; onSaved: () => Promise<void> }) {
  const isBlock = operation.action === 'block';
  const isRelease = operation.action === 'unblock';
  const defaultDate = isBlock ? today() : isRelease ? today() : ipo.allotment_date > today() ? today() : ipo.allotment_date;
  const [date, setDate] = useState(defaultDate);
  const [confirmed, setConfirmed] = useState(false), [busy, setBusy] = useState(false), [error, setError] = useState('');
  const [requestId] = useState(() => crypto.randomUUID());
  const totalAmount = sumMoney(apps, 'amount');

  async function save(event: React.FormEvent) {
    event.preventDefault(); if (busy || !confirmed) return;
    setBusy(true); setError('');
    try { await api('/application-groups/update', { request_id: requestId, ipo_id: ipo.id, application_ids: operation.ids, action: operation.action, date, confirmed }); await onSaved(); onClose(); }
    catch (err) { setError((err as Error).message); } finally { setBusy(false); }
  }

  const title = isBlock ? 'Confirm bank blocks' : isRelease ? 'Confirm money unblocked' : 'No shares allotted';
  const subtitle = isBlock
    ? `${ipo.company} · ${apps.length} applicants · ${inr(totalAmount)} total`
    : `${ipo.company} / ${apps.length} applicants`;

  return <Dialog title={title} subtitle={subtitle} onClose={onClose} dismissible={!busy}>
    <form className="entry-form ipo-group-form" onSubmit={save} aria-busy={busy}><div className="ipo-group-body"><fieldset disabled={busy}>
      <ul className="ipo-confirm-people">{apps.map(a => <li key={a.id}>{person(a.participant_id)}<span>{isBlock ? `${inr(a.amount)} blocked` : isRelease ? `${inr(a.amount)} released` : 'Not allotted'}</span></li>)}</ul>
      <details className="form-more"><summary>{isBlock ? 'Blocked on' : isRelease ? 'Unblocked on' : 'Result date'} {dateLabel(date)} / change</summary><label>{isBlock ? 'Blocked on' : isRelease ? 'Unblocked on' : 'Result date'}<EditableDate name="date" label={isBlock ? 'Blocked on' : isRelease ? 'Unblocked on' : 'Result date'} value={date} disabled={busy} onChange={setDate} /></label></details>
      <label className="ipo-check ipo-confirm">
        <input type="checkbox" required checked={confirmed} onChange={e => setConfirmed(e.target.checked)} />
        {isBlock
          ? 'Bank / UPI mandates are blocked for everyone listed. This does not move cash.'
          : isRelease
            ? 'Their bank blocks were released. This does not record money returned to me.'
            : 'Everyone listed received zero shares.'}
      </label>
    </fieldset>{error && <div className="error" role="alert">{error}</div>}</div><footer><span>{isBlock ? 'No cash movement posted' : isRelease ? 'No cash receipt recorded' : 'No profit split needed'}</span><button type="button" className="button secondary" disabled={busy} onClick={onClose}>Cancel</button><button className="button primary" disabled={busy || !confirmed}>{busy ? 'Saving...' : 'Save for everyone'}</button></footer></form>
  </Dialog>;
}
