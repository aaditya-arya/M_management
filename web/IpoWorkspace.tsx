import { useState } from 'react';
import { Plus, LoaderCircle } from 'lucide-react';
import { api, today, dateLabel, inr, timesMoney } from './api';
import type { Row, Snapshot } from './api';
import { Dialog } from './forms';
import { EditableDate } from './EditableDate';
import './ipo-workspace.css';

const waiting = ['Draft', 'Submitted', 'Mandate Pending', 'Block Confirmed', 'Allotment Pending'];
const final = ['Not Allotted', 'Rejected', 'Allotted', 'Partially Sold', 'Fully Sold'];
const basisPoints = (text: string) => { const [whole, fraction = ''] = text.split('.'); return Number(whole) * 100 + Number(fraction.padEnd(2, '0')); };
type Props = { data: Snapshot; initialIpo?: string; onSaved: () => Promise<void>; onOpen: (kind: string, record: Row) => void; onAction: (kind: string, record?: Row) => void };
type Operation = { action: 'review' | 'not_allotted' | 'unblock'; ids: string[] };

export function IpoWorkspace({ data, initialIpo, onSaved, onOpen, onAction }: Props) {
  const [ipoId, setIpoId] = useState(initialIpo || data.ipos[0]?.id || '');
  const [selected, setSelected] = useState<string[]>([]);
  const [adding, setAdding] = useState(false);
  const [operation, setOperation] = useState<Operation | null>(null);
  const ipo = data.ipos.find(i => i.id === ipoId);
  const apps = data.applications.filter(a => a.ipo_id === ipoId);
  const pending = apps.filter(a => waiting.includes(a.status));
  const chosen = apps.filter(a => selected.includes(a.id));
  const drafts = chosen.filter(a => a.status === 'Draft');
  const noShares = chosen.filter(a => waiting.includes(a.status));
  const releases = chosen.filter(a => a.block_confirmed && !a.unblocked && final.includes(a.status));
  const person = (id: string) => data.people.find(p => p.id === id)?.name || 'Applicant';
  if (!ipo) return <section className="ipo-workspace panel"><h2>Start with an IPO</h2><button className="button primary" onClick={() => onAction('ipo')}>Add an IPO</button></section>;
  return <section className="ipo-workspace panel" aria-label="IPO applicants and results">
    <div className="ipo-workspace-heading"><label>Choose IPO<select value={ipoId} onChange={event => { setIpoId(event.target.value); setSelected([]); }}>{data.ipos.map(i => <option key={i.id} value={i.id}>{i.company}</option>)}</select></label><button className="button primary" onClick={() => setAdding(true)}><Plus size={17}/>Add applicants</button></div>
    <div className="ipo-workspace-counts"><span><strong>{apps.length}</strong> applied</span><span><strong>{apps.filter(a => a.allotted_qty > 0).length}</strong> got shares</span><span><strong>{apps.filter(a => a.status === 'Not Allotted').length}</strong> not allotted</span><span><strong>{pending.length}</strong> awaiting result</span></div>
    {apps.length ? <>
      <div className="ipo-group-actions"><label className="ipo-check"><input type="checkbox" aria-label="Select all applicants" checked={apps.length > 0 && chosen.length === apps.length} onChange={event => setSelected(event.target.checked ? apps.map(a => a.id) : [])}/>{chosen.length ? `${chosen.length} selected` : 'Select applicants'}</label><div>
        <button className="button secondary" disabled={!pending.length} onClick={() => setOperation({ action: 'not_allotted', ids: pending.map(a => a.id) })}>Nobody allotted</button>
        {!!noShares.length && <button className="button secondary" onClick={() => setOperation({ action: 'not_allotted', ids: noShares.map(a => a.id) })}>Not allotted ({noShares.length})</button>}
        {!!drafts.length && <button className="button secondary" onClick={() => setOperation({ action: 'review', ids: drafts.map(a => a.id) })}>Record review ({drafts.length})</button>}
        {!!releases.length && <button className="button secondary" onClick={() => setOperation({ action: 'unblock', ids: releases.map(a => a.id) })}>Money unblocked ({releases.length})</button>}
      </div></div>
      <div className="ipo-applicants">{apps.map(a => <div className="ipo-applicant" key={a.id}>
        <label className="ipo-check"><input type="checkbox" aria-label={`Select ${person(a.participant_id)}`} checked={selected.includes(a.id)} onChange={event => setSelected(event.target.checked ? [...selected, a.id] : selected.filter(id => id !== a.id))}/><strong>{person(a.participant_id)}</strong></label>
        <span>{a.lots} {a.lots === 1 ? 'lot' : 'lots'} · {inr(a.amount)}</span><span className="ipo-result">{a.status === 'Draft' ? a.compliance_status === 'Approved' ? 'Ready for result' : 'Awaiting review' : a.status}{a.status === 'Not Allotted' && a.block_confirmed && !a.unblocked && <small>Bank release pending</small>}</span>
        <div className="ipo-row-actions">{a.compliance_status !== 'Approved' && a.status === 'Draft' && <button className="text-button" onClick={() => setOperation({ action: 'review', ids: [a.id] })}>Record review</button>}{a.compliance_status === 'Approved' && ['Block Confirmed', 'Allotment Pending'].includes(a.status) && <button className="text-button" onClick={() => onAction('allotment', a)}>Got shares</button>}<button className="text-button" onClick={() => onOpen('application', a)}>Details</button></div>
      </div>)}</div>
    </> : <p className="muted">Choose the people who applied. Enter their shared details once.</p>}
    {adding && <AddApplicants key={ipo.id} ipo={ipo} data={data} onClose={() => setAdding(false)} onSaved={onSaved} onIndividual={() => { setAdding(false); onAction('application', { ipo_id: ipo.id }); }}/>}
    {operation && <GroupUpdate key={operation.action + operation.ids.join(',')} operation={operation} ipo={ipo} apps={apps.filter(a => operation.ids.includes(a.id))} person={person} onClose={() => setOperation(null)} onSaved={async () => { await onSaved(); setSelected([]); }} onReview={() => setOperation({ action: 'review', ids: apps.filter(a => operation.ids.includes(a.id) && a.status === 'Draft' && a.compliance_status !== 'Approved').map(a => a.id) })}/>}
  </section>;
}

function AddApplicants({ ipo, data, onClose, onSaved, onIndividual }: { ipo: Row; data: Snapshot; onClose: () => void; onSaved: () => Promise<void>; onIndividual: () => void }) {
  const available = data.people.filter(p => p.status === 'Active' && !data.applications.some(a => a.ipo_id === ipo.id && a.participant_id === p.id));
  const [ids, setIds] = useState<string[]>([]), [lots, setLots] = useState('1'), [bid, setBid] = useState(String(ipo.price));
  const [applied, setApplied] = useState(today() < ipo.open_date ? ipo.open_date : today() > ipo.close_date ? ipo.close_date : today());
  const [share, setShare] = useState(''), [loss, setLoss] = useState('0'), [profitRef, setProfitRef] = useState(''), [lossRef, setLossRef] = useState('');
  const [effective, setEffective] = useState(ipo.open_date), [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [requestId] = useState(() => crypto.randomUUID());
  async function save(event: React.FormEvent) {
    event.preventDefault(); if (busy || !ids.length || !confirmed) return;
    setBusy(true); setError('');
    try {
      const participantBps = basisPoints(share);
      await api('/application-groups/register', { request_id: requestId, applications: ids.map(id => ({ ipo_id: ipo.id, participant_id: id, holder_id: id, beneficial_owner_id: id, applied_date: applied, lots: Number(lots), bid, participant_bps: participantBps, owner_bps: 10000 - participantBps, loss_participant_bps: basisPoints(loss), agreement_reference: profitRef, loss_reference: lossRef, effective_date: effective })) });
      await onSaved(); onClose();
    } catch (err) { setError((err as Error).message); } finally { setBusy(false); }
  }
  return <Dialog title="Who applied?" subtitle={ipo.company} onClose={onClose} dismissible={!busy}>
    <form className="entry-form ipo-group-form" onSubmit={save} aria-busy={busy}><div className="ipo-group-body"><fieldset disabled={busy}>
      {available.length ? <><div className="ipo-picker-heading"><span>Choose applicants</span><button type="button" className="text-button" onClick={() => setIds(ids.length === available.length ? [] : available.map(p => p.id))}>{ids.length === available.length ? 'Clear selection' : 'Select everyone'}</button></div><div className="ipo-people-picker">{available.map(p => <label className="ipo-check" key={p.id}><input type="checkbox" checked={ids.includes(p.id)} onChange={event => setIds(event.target.checked ? [...ids, p.id] : ids.filter(id => id !== p.id))}/>{p.name}</label>)}</div></> : <p>Everyone active already has an application here, or no participants have been added.</p>}
      <div className="form-fields"><label>Lots per person<input type="number" min="1" step="1" required value={lots} onChange={e => setLots(e.target.value)}/></label><label>Price per share (₹)<input type="number" min={ipo.price_low} max={ipo.price} step="0.01" required value={bid} onChange={e => setBid(e.target.value)}/></label></div>
      <p className="ipo-entry-total">{Number.isSafeInteger(Number(lots)) && Number(lots) > 0 ? inr(timesMoney(bid, Number(lots) * ipo.lot_size), 2) : '—'} per person · {ids.length} selected</p>
      <details className="form-more"><summary>Applied on {dateLabel(applied)} · change date</summary><div className="form-fields"><label>Applied on<EditableDate name="applied_date" label="Applied on" value={applied} disabled={busy} onChange={setApplied}/></label></div></details>
      <div className="ipo-shared-agreement"><h3>Shared profit & loss arrangement</h3><div className="form-fields">
        <label>Participant profit share (%)<input aria-label="Participant profit share (%)" type="number" min="0" max="100" step="0.01" required value={share} onChange={e => setShare(e.target.value)}/><small>Your share: {share ? (10000 - basisPoints(share)) / 100 : '—'}%</small></label>
        <label>Participant loss share (%)<input type="number" min="0" max="100" step="0.01" required value={loss} onChange={e => setLoss(e.target.value)}/></label>
        <label>Profit agreement reference<input required minLength={3} maxLength={100} value={profitRef} onChange={e => setProfitRef(e.target.value)}/></label><label>Separate loss agreement reference<input required minLength={3} maxLength={100} value={lossRef} onChange={e => setLossRef(e.target.value)}/></label>
        <label>Agreement effective from<EditableDate name="effective_date" label="Agreement effective from" value={effective} disabled={busy} onChange={setEffective}/></label>
      </div></div>
      <label className="ipo-check ipo-confirm"><input type="checkbox" required checked={confirmed} onChange={e => setConfirmed(e.target.checked)}/>Each selected person is the applicant, securities holder and beneficial owner, and these same agreements apply to everyone selected.</label>
      <button type="button" className="text-button" onClick={onIndividual}>Different ownership or agreements? Add individually</button>
    </fieldset>{error && <div className="error" role="alert">{error}</div>}</div>
      <footer><span>References generated automatically</span><button type="button" className="button secondary" disabled={busy} onClick={onClose}>Cancel</button><button className="button primary" disabled={busy || !ids.length || !confirmed}>{busy ? <LoaderCircle size={16} className="spin"/> : null}{busy ? 'Saving…' : `Add ${ids.length || ''} applicant${ids.length === 1 ? '' : 's'}`}</button></footer>
    </form>
  </Dialog>;
}

function GroupUpdate({ operation, ipo, apps, person, onClose, onSaved, onReview }: { operation: Operation; ipo: Row; apps: Row[]; person: (id: string) => string; onClose: () => void; onSaved: () => Promise<void>; onReview: () => void }) {
  const isReview = operation.action === 'review', isRelease = operation.action === 'unblock';
  const [date, setDate] = useState(isReview || isRelease ? today() : ipo.allotment_date > today() ? today() : ipo.allotment_date);
  const [reference, setReference] = useState(''), [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [requestId] = useState(() => crypto.randomUUID());
  const needsReview = !isReview && apps.some(a => a.compliance_status !== 'Approved');
  async function save(event: React.FormEvent) {
    event.preventDefault(); if (busy || needsReview || !confirmed) return;
    setBusy(true); setError('');
    try { await api('/application-groups/update', { request_id: requestId, ipo_id: ipo.id, application_ids: operation.ids, action: operation.action, date, reference, confirmed }); await onSaved(); onClose(); }
    catch (err) { setError((err as Error).message); } finally { setBusy(false); }
  }
  const title = isReview ? 'Record shared review' : isRelease ? 'Confirm money unblocked' : 'No shares allotted';
  return <Dialog title={title} subtitle={`${ipo.company} · ${apps.length} applicant${apps.length === 1 ? '' : 's'}`} onClose={onClose} dismissible={!busy}>
    <form className="entry-form ipo-group-form" onSubmit={save} aria-busy={busy}><div className="ipo-group-body"><fieldset disabled={busy}>
      <ul className="ipo-confirm-people">{apps.map(a => <li key={a.id}>{person(a.participant_id)}<span>{isReview ? 'Review approval' : isRelease ? 'Block released' : 'Not allotted'}</span></li>)}</ul>
      {needsReview ? <div className="ipo-review-needed" role="status"><p>A professional review is still missing for {apps.filter(a => a.compliance_status !== 'Approved').length} applicant(s). Record the actual approval once for this group, then save the result.</p><button type="button" className="button secondary" onClick={onReview}>Record shared review</button></div> : <>
        {isReview && <label>Professional name and review reference<input required minLength={5} maxLength={250} value={reference} onChange={e => setReference(e.target.value)}/></label>}
        <label>{isReview ? 'Reviewed on' : isRelease ? 'Unblocked on' : 'Result date'}<EditableDate name="date" label={isReview ? 'Reviewed on' : isRelease ? 'Unblocked on' : 'Result date'} value={date} disabled={busy} onChange={setDate}/></label>
        <label className="ipo-check ipo-confirm"><input type="checkbox" required checked={confirmed} onChange={e => setConfirmed(e.target.checked)}/>{isReview ? 'The professional approved these arrangements for every person listed.' : isRelease ? 'The bank has released the blocked money for everyone listed. This does not record money returned to me.' : 'I checked the results: everyone listed received zero shares.'}</label>
      </>}
    </fieldset>{error && <div className="error" role="alert">{error}</div>}</div><footer><span>{isRelease ? 'No cash receipt recorded' : 'One save for everyone listed'}</span><button type="button" className="button secondary" disabled={busy} onClick={onClose}>Cancel</button><button className="button primary" disabled={busy || needsReview || !confirmed}>{busy ? 'Saving…' : isReview ? 'Save review' : 'Save for everyone'}</button></footer></form>
  </Dialog>;
}
