import { EditableDate } from './EditableDate';
import type { Row } from './api';

export const toBasisPoints = (value: string) => {
  const [whole, fraction = ''] = value.split('.');
  return Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
};

export function saleAgreement(split: Row, saleDate: string) {
  const participant = toBasisPoints(String(split.participant_percent ?? ''));
  return { participant_bps: participant, owner_bps: 10000 - participant,
    loss_participant_bps: toBasisPoints(String(split.loss_percent ?? '0')),
    effective_date: split.effective_date || saleDate,
    agreement_reference: split.agreement_reference || '', loss_reference: split.loss_reference || '',
    confirmed: split.confirmed === true };
}

export function SaleSplit({ value, onChange, saleDate, disabled }: { value: Row; onChange: (value: Row) => void; saleDate: string; disabled: boolean }) {
  const set = (key: string, next: unknown) => onChange({ ...value, [key]: next, confirmed: key === 'confirmed' ? next : false });
  return <section className="sale-split" aria-label="Split the sale result"><h3>Split the sale result</h3>
    <div className="form-fields"><label>Participant gets (%)<input aria-label="Participant gets (%)" type="number" required min="0" max="100" step="0.01" disabled={disabled} value={value.participant_percent ?? ''} onChange={event => set('participant_percent', event.target.value)}/><small>You keep {value.participant_percent === undefined || value.participant_percent === '' ? '—' : (10000 - toBasisPoints(value.participant_percent)) / 100}% of profit.</small></label>
      <label>Participant covers losses (%)<input type="number" required min="0" max="100" step="0.01" disabled={disabled} value={value.loss_percent ?? '0'} onChange={event => set('loss_percent', event.target.value)}/></label>
    </div>
    <label className="ipo-check ipo-confirm"><input type="checkbox" required disabled={disabled} checked={value.confirmed === true} onChange={event => set('confirmed', event.target.checked)}/>These are our agreed profit and loss shares.</label>
    <details className="form-more"><summary>Agreement details (optional)</summary><div className="form-fields">
      <label>Profit agreement reference<input disabled={disabled} maxLength={250} value={value.agreement_reference || ''} onChange={event => set('agreement_reference', event.target.value)}/></label>
      <label>Separate loss agreement reference<input disabled={disabled} maxLength={250} value={value.loss_reference || ''} onChange={event => set('loss_reference', event.target.value)}/></label>
      <label>Split effective from<EditableDate name="split_date" label="Split effective from" value={value.effective_date || saleDate} disabled={disabled} onChange={next => set('effective_date', next)}/></label>
    </div></details>
  </section>;
}
