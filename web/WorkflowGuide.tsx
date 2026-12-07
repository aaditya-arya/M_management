import { useEffect, useRef } from 'react';
import { ArrowRight, ChevronLeft, ChevronRight, Compass } from 'lucide-react';
import type { Page } from './navigation';
import './workflow.css';

type Step = { title: string; page: Page; path: string; instructions: string[]; note?: string };
const adminSteps: Step[] = [
  { title: 'People & IPO', page: 'People', path: 'People / Add record / IPO issue', instructions: ['Add the people who applied.', 'Paste the IPOji link, check the filled details and save the IPO.'] },
  { title: 'Applicants & results', page: 'Applications', path: 'Applications / Choose IPO / Add applicants', instructions: ['Select everyone who applied, check the per-person amount and optionally mark that mandates are already blocked. You can also mark bank blocks or releases for everyone together.', 'Nobody got shares? Choose Nobody allotted, confirm the names and save once. For a mixed result, select only the people who received no shares.'], note: 'No shares means no profit split or review paperwork for this result. Record bank blocks and unblocks as they actually happen.' },
  { title: 'Shares & profit', page: 'Investments & Shares', path: 'Only if someone received shares', instructions: ['For a positive allotment, select Got shares on the applicant row to complete the funding review, bank block and share debit checklist.', 'Record the sale when shares are sold. Choose the agreed profit and loss split then; existing splits are reused. Confirm the bank receipt and record any actual profit payment.'], note: 'Skip this step when nobody received shares.' },
  { title: 'Money & statements', page: 'Reports', path: 'Capital / Settlements / Reports', instructions: ['Use Send / return money in Applications or Capital Management to record verified cash advances or unused funds returned across multiple people at once. A bank unblock is separate from money actually returned to you.', 'Use Settlements for actual profit payments, and Reports for statements. Optional participant logins are under Settings.'], note: 'Dates and bank references belong to real payments and receipts. Only a verified capital return reduces an outstanding advance.' },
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
    <div className="workflow-intro"><Compass size={25}/><div><h2>{admin ? 'Start with who applied' : 'Find your records and statements'}</h2><p>{admin ? 'Use only the steps you need. If nobody received shares, no profit setup is needed.' : 'A guide to your read-only workspace.'}</p></div></div>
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
