import { useEffect, useRef } from 'react';
import { ArrowRight, ChevronLeft, ChevronRight, Compass } from 'lucide-react';
import type { Page } from './navigation';
import './workflow.css';

type Step = { title: string; page: Page; path: string; instructions: string[]; note?: string };
const adminSteps: Step[] = [
  { title: 'People & issues', page: 'People', path: 'People → Add a participant; then Add record → IPO issue', instructions: ['Create the participant profiles you need for the applicant, securities holder and beneficial owner.', 'Add the issue by pasting its IPOji page link and selecting Fill from link. Review the dates, price band and lot size, then save. Manual entry is also available.'] },
  { title: 'Capital & advances', page: 'Capital Management', path: 'Add record → Capital movement', instructions: ['Choose Opening Capital or Additional Capital for money from the capital provider. Select Capital provider / no participant.', 'After an actual transfer, record Advance to Participant with the participant, amount, date and bank reference.'], note: 'Record only verified payments or receipts. A mandate block does not move administrator cash.' },
  { title: 'Application & agreements', page: 'Applications', path: 'Applications → Choose IPO → Add applicants', instructions: ['Select everyone who applied. Lots and the issue price are filled in; enter shared profit/loss terms once. Application references are generated automatically.', 'Confirm the same ownership roles and agreements apply to the selected people, then save. Use Add individually for different arrangements.'], note: 'Agreements are frozen at registration. Confirm their terms before saving.' },
  { title: 'Review & mandate', page: 'Applications', path: 'Applications → select applicants → Record review', instructions: ['Record an actual professional approval once for the selected draft applications. Enter the professional name, review reference and date.', 'For a successful allotment, use Details → Update status to record a verified mandate block. A final no-allotment result can be saved directly after review.'], note: 'The confirmed mandate block must match the application amount. Status updates do not debit cash.' },
  { title: 'Allotment & returns', page: 'Applications', path: 'Applications → Choose IPO → Nobody allotted', instructions: ['If everyone received zero shares, select Nobody allotted, check the listed names and save once. For some applicants only, select those people and choose Not allotted. Use Got shares for a verified positive allotment.', 'Select released applications and choose Money unblocked when the bank releases their blocks. Record Capital movement → Unused Funds Returned only after money actually returns to you.'], note: 'An unblock releases funds in the participant’s account. Only a verified capital return reduces their outstanding advance.' },
  { title: 'Sale & bank receipt', page: 'Investments & Shares', path: 'Investments → open a holding → Record sale', instructions: ['Enter the actual quantity, sale price, charges, date and contract reference. Partial sales are supported.', 'Then open the sale under Recorded sales. Select Confirm proceeds received only after verifying the administrator’s bank receipt.'], note: 'The sale recognizes profit once. The separate receipt records cash received against the receivable.' },
  { title: 'Profit settlement', page: 'Settlements', path: 'Settlements; then Add record → Profit settlement', instructions: ['Check the participant’s entitlement, already paid amount and remaining payable.', 'Record the verified profit payment against its application with the amount, date and bank reference.'], note: 'Payment must fit the positive application and participant payable and available administrator cash. Capital returns are recorded separately.' },
  { title: 'Reconcile & correct', page: 'Reconciliation', path: 'Capital → Review reconciliation', instructions: ['Review the work queue for missing evidence, unconfirmed receipts, advances and unpaid profit.', 'When everything is resolved, open the application and select Reconcile. For an incorrect posting, open Transactions and review Post correction / reversal.'], note: 'Corrections preserve history. Reverse dependent settlements and receipts before trades, and trades before allotments.' },
  { title: 'Reports & access', page: 'Reports', path: 'Reports → select report and filters → Download PDF / XLSX / CSV', instructions: ['Select a report type and any participant, issue or date filters, then download the statement.', 'Optional: Settings & preferences → Create participant login gives a participant read-only access to their own records.'], note: 'Date-filtered reports show movements during the selected period. Clear dates for inception-to-date balances.' },
];
const participantSteps: Step[] = [
  { title: 'Your records', page: 'Applications', path: 'Applications → open a row', instructions: ['Review the status, agreements, professional review and evidence for your applications.', 'Your account is read only. Ask the administrator to investigate missing or incorrect records.'] },
  { title: 'Holdings & payments', page: 'Investments & Shares', path: 'Investments; then Settlements', instructions: ['Review your allotted shares, recorded sales and receipt status in Investments.', 'Open Settlements to see your entitlement, payments and remaining payable. Market prices are manual estimates.'] },
  { title: 'Your statements', page: 'Reports', path: 'Reports → choose report and dates → Download', instructions: ['Download PDF, XLSX or CSV statements for your accessible records.', 'Clear date filters for inception-to-date balances. Your account cannot access another participant’s records.'] },
];

export function WorkflowGuide({ admin, onNavigate, selectedStep, onSelect }: { admin: boolean; onNavigate: (page: Page) => void; selectedStep: number; onSelect: (step: number) => void }) {
  const steps = admin ? adminSteps : participantSteps;
  const selected = Math.min(selectedStep, steps.length - 1);
  const step = steps[selected];
  const heading = useRef<HTMLHeadingElement>(null);
  const previousStep = useRef(selected);
  useEffect(() => {
    if (previousStep.current !== selected) {
      heading.current?.focus({ preventScroll: true });
      heading.current?.scrollIntoView({ block: 'nearest' });
      previousStep.current = selected;
    }
  }, [selected]);
  return <section className="workflow-guide" aria-label="Ledger workflow">
    <div className="workflow-intro"><Compass size={25}/><div><h2>{admin ? 'From first record to final statement' : 'Find your records and statements'}</h2><p>{admin ? 'Follow this order for each application. These steps explain the workflow; they do not mark records complete.' : 'A guide to your read-only workspace.'}</p></div></div>
    <div className="workflow-layout">
      <nav className="workflow-steps" aria-label="Workflow steps"><ol>{steps.map((item, index) => <li key={item.title}><button aria-current={selected === index ? 'step' : undefined} aria-controls="workflow-instructions" onClick={() => onSelect(index)}><span>{index + 1}</span>{item.title}</button></li>)}</ol></nav>
      <article className="workflow-detail panel" id="workflow-instructions" aria-labelledby="workflow-title">
        <div className="eyebrow">Step {selected + 1} of {steps.length}</div><h2 id="workflow-title" ref={heading} tabIndex={-1}>{step.title}</h2>
        <p className="workflow-path">{step.path}</p><ol>{step.instructions.map(instruction => <li key={instruction}>{instruction}</li>)}</ol>
        {step.note && <p className="workflow-note">{step.note}</p>}
        <button className="button primary" onClick={() => onNavigate(step.page)}>Open {step.page === 'Investments & Shares' ? 'Investments' : step.page}<ArrowRight size={17}/></button>
        <div className="workflow-paging"><button className="button secondary" disabled={selected === 0} onClick={() => onSelect(selected - 1)}><ChevronLeft size={16}/>Previous step</button><button className="button secondary" disabled={selected === steps.length - 1} onClick={() => onSelect(selected + 1)}>Next step<ChevronRight size={16}/></button></div>
      </article>
    </div>
  </section>;
}
