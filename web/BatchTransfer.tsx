import { useMemo, useState } from 'react';
import { LoaderCircle, ShieldCheck } from 'lucide-react';
import { api, dateLabel, decimal, inr, minor, today } from './api';
import type { Row, Snapshot } from './api';
import { Dialog } from './forms';
import { EditableDate } from './EditableDate';

type TransferKind = 'Advance to Participant' | 'Unused Funds Returned';

type Props = {
  data: Snapshot;
  initialKind?: TransferKind;
  ipo?: Row;
  defaultPersonIds?: string[];
  onClose: () => void;
  onSaved: () => Promise<void>;
};

function defaultAmounts(data: Snapshot, kind: TransferKind, ipo?: Row): Record<string, string> {
  const map: Record<string, string> = {};
  for (const p of data.people) {
    if (kind === 'Unused Funds Returned') {
      map[p.id] = minor(p.outstanding) > 0n ? decimal(minor(p.outstanding)) : '';
    } else if (ipo) {
      const app = data.applications.find(a => a.ipo_id === ipo.id && a.participant_id === p.id);
      map[p.id] = app ? String(app.amount) : '';
    } else {
      map[p.id] = '';
    }
  }
  return map;
}

function defaultSelection(data: Snapshot, kind: TransferKind, ipo?: Row, defaultPersonIds?: string[]): string[] {
  if (defaultPersonIds?.length) return defaultPersonIds;
  if (kind === 'Unused Funds Returned') {
    return data.people.filter(p => minor(p.outstanding) > 0n).map(p => p.id);
  }
  if (ipo) {
    return data.applications.filter(a => a.ipo_id === ipo.id).map(a => a.participant_id);
  }
  return [];
}

export function BatchTransferDialog({ data, initialKind = 'Advance to Participant', ipo, defaultPersonIds, onClose, onSaved }: Props) {
  const [kind, setKind] = useState<TransferKind>(initialKind);
  const [selected, setSelected] = useState<string[]>(() => defaultSelection(data, initialKind, ipo, defaultPersonIds));
  const [amounts, setAmounts] = useState<Record<string, string>>(() => defaultAmounts(data, initialKind, ipo));
  const [sharedAmount, setSharedAmount] = useState(() => {
    if (initialKind === 'Advance to Participant' && ipo) {
      const firstApp = data.applications.find(a => a.ipo_id === ipo.id);
      return firstApp ? String(firstApp.amount) : '';
    }
    return '';
  });
  const [date, setDate] = useState(today());
  const [reference, setReference] = useState('');
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [requestId, setRequestId] = useState(() => crypto.randomUUID());

  const activePeople = useMemo(
    () => data.people.filter(p => p.status === 'Active' || minor(p.outstanding) > 0n),
    [data.people]
  );

  function switchKind(nextKind: TransferKind) {
    if (busy || nextKind === kind) return;
    setKind(nextKind);
    setSelected(defaultSelection(data, nextKind, ipo));
    setAmounts(defaultAmounts(data, nextKind, ipo));
    setConfirmed(false);
    setError('');
    setRequestId(crypto.randomUUID());
  }

  function applySharedAmount() {
    if (!sharedAmount.trim()) return;
    setAmounts(prev => {
      const next = { ...prev };
      for (const id of selected) next[id] = sharedAmount.trim();
      return next;
    });
  }

  const items = selected
    .map(id => {
      const app = ipo ? data.applications.find(a => a.ipo_id === ipo.id && a.participant_id === id) : undefined;
      return {
        participant_id: id,
        amount: (amounts[id] || '').trim(),
        application_id: app?.id || null,
      };
    });

  const validItems = items.filter(item => /^\d{1,9}(\.\d{1,2})?$/.test(item.amount) && minor(item.amount) > 0n);
  const totalMinor = validItems.reduce((sum, item) => sum + minor(item.amount), 0n);
  const totalDecimal = decimal(totalMinor);
  const isAdvance = kind === 'Advance to Participant';
  const cashMinor = minor(data.kpis.cash);
  const exceedsCash = isAdvance && totalMinor > cashMinor;

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy || !confirmed || !selected.length) return;
    if (validItems.length !== items.length) {
      setError('Enter a valid amount greater than zero for every selected person.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await api('/capital/batch', {
        request_id: requestId,
        kind,
        date,
        reference: reference.trim(),
        confirmed: true,
        items,
      });
      await onSaved();
      onClose();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog
      title="Send or return money"
      subtitle={ipo ? `${ipo.company} · Available cash ${inr(data.kpis.cash)}` : `Available cash ${inr(data.kpis.cash)}`}
      onClose={onClose}
      dismissible={!busy}
      wide
    >
      <form className="entry-form ipo-group-form" onSubmit={submit} aria-busy={busy}>
        <div className="ipo-group-body">
          <fieldset disabled={busy}>
            <div className="batch-mode-tabs" role="tablist" aria-label="Transfer direction">
              <button
                type="button"
                role="tab"
                aria-selected={isAdvance}
                className={isAdvance ? 'button primary' : 'button secondary'}
                onClick={() => switchKind('Advance to Participant')}
              >
                Send money (Advance)
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={!isAdvance}
                className={!isAdvance ? 'button primary' : 'button secondary'}
                onClick={() => switchKind('Unused Funds Returned')}
              >
                Money returned to you
              </button>
            </div>

            {isAdvance && (
              <div className="batch-fill-row">
                <label>
                  <span>Same amount for selected (₹)</span>
                  <input
                    type="number"
                    step="0.01"
                    min="0.01"
                    placeholder="e.g. 14964.00"
                    value={sharedAmount}
                    onChange={e => setSharedAmount(e.target.value)}
                  />
                </label>
                <button type="button" className="button secondary" disabled={!selected.length || !sharedAmount} onClick={applySharedAmount}>
                  Apply to selected ({selected.length})
                </button>
              </div>
            )}

            <div className="ipo-picker-heading">
              <span>{isAdvance ? 'Select people receiving money' : 'Select people returning unused money'}</span>
              <button
                type="button"
                className="text-button"
                onClick={() => {
                  const pool = isAdvance ? activePeople : activePeople.filter(p => minor(p.outstanding) > 0n);
                  const target = pool.length ? pool : activePeople;
                  setSelected(selected.length === target.length ? [] : target.map(p => p.id));
                }}
              >
                {selected.length ? 'Clear selection' : 'Select all'}
              </button>
            </div>

            <div className="batch-people-list">
              {activePeople.map(p => {
                const checked = selected.includes(p.id);
                return (
                  <div className={`batch-person-row ${checked ? 'selected' : ''}`} key={p.id}>
                    <label className="ipo-check">
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={e => setSelected(e.target.checked ? [...selected, p.id] : selected.filter(id => id !== p.id))}
                      />
                      <div>
                        <strong>{p.name}</strong>
                        <small>Outstanding: {inr(p.outstanding)}</small>
                      </div>
                    </label>
                    <label className="batch-amount-field">
                      <span>Amount (₹)</span>
                      <input
                        type="number"
                        step="0.01"
                        min="0.01"
                        disabled={!checked}
                        required={checked}
                        placeholder="0.00"
                        value={amounts[p.id] ?? ''}
                        onChange={e => setAmounts(prev => ({ ...prev, [p.id]: e.target.value }))}
                      />
                    </label>
                  </div>
                );
              })}
              {!activePeople.length && <p className="muted">Add participants first before recording transfers.</p>}
            </div>

            <div className="batch-summary-bar">
              <span>
                Total {isAdvance ? 'to send' : 'returned'}: <strong>{inr(totalDecimal, 2)}</strong> ({validItems.length} {validItems.length === 1 ? 'person' : 'people'})
              </span>
              {exceedsCash && <span className="negative">Exceeds available cash ({inr(data.kpis.cash, 2)})</span>}
            </div>

            <div className="form-fields">
              <label>
                <span>Bank / UPI reference</span>
                <input
                  type="text"
                  required
                  minLength={3}
                  maxLength={100}
                  placeholder="UTR or bank transfer reference"
                  value={reference}
                  onChange={e => setReference(e.target.value)}
                />
              </label>
              <label>
                <span>Money moved on</span>
                <EditableDate name="date" label="Money moved on" value={date} disabled={busy} onChange={setDate} />
              </label>
            </div>

            <label className="ipo-check ipo-confirm">
              <input type="checkbox" required checked={confirmed} onChange={e => setConfirmed(e.target.checked)} />
              I have verified the actual bank / UPI transfers on {dateLabel(date)}.
            </label>
          </fieldset>
          {error && <div className="error" role="alert">{error}</div>}
        </div>
        <footer>
          <span><ShieldCheck size={15} /> Atomic & balanced</span>
          <button type="button" className="button secondary" disabled={busy} onClick={onClose}>Cancel</button>
          <button className="button primary" disabled={busy || !confirmed || !selected.length || exceedsCash}>
            {busy ? <LoaderCircle size={16} className="spin" /> : null}
            {busy ? 'Saving…' : isAdvance ? `Send ${inr(totalDecimal)}` : `Record ${inr(totalDecimal)} returned`}
          </button>
        </footer>
      </form>
    </Dialog>
  );
}
