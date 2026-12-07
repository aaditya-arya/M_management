import { useEffect, useRef, useState } from 'react';
import { X, LoaderCircle, ShieldCheck, Info } from 'lucide-react';
import { api, today, inr, dateLabel } from './api';
import { EditableDate } from './EditableDate';
import { SaleSplit, saleAgreement } from './SaleSplit';
import './ipo-import.css';
import type { Row, Snapshot } from './api';

type Field={name:string;label:string;type?:string;options?:{value:string;label:string}[];value?:string;required?:boolean;hint?:string;min?:string;max?:string;step?:string;placeholder?:string;advanced?:boolean};
export type Action={kind:string;record?:Row};
const option=(value:string,label?:string)=>({value,label:label||value});

function placeholder(field:Field) {
  if(field.placeholder)return field.placeholder;
  if(field.type==='number')return ['lots','lot_size','quantity'].includes(field.name)?'Enter quantity':'0.00';
  if(field.type==='password')return 'At least 8 characters';
  if(field.type==='email')return 'Email address';
  if(field.name==='name')return 'Enter their full name';
  if(field.name==='company')return 'Enter the company name';
  if(field.name.includes('reference'))return 'UTR, bank or document reference';
  if(field.name==='official_url')return 'https://';
  if(field.type==='textarea')return 'Add useful context';
  return `Enter ${field.label.toLowerCase()}`;
}

export function Dialog({title,subtitle,onClose,children,wide=false,dismissible=true}:{title:string;subtitle?:string;onClose:()=>void;children:React.ReactNode;wide?:boolean;dismissible?:boolean}) {
  const ref=useRef<HTMLDialogElement>(null);
  useEffect(()=>{const el=ref.current;el?.showModal();const viewport=window.visualViewport;const fit=()=>{el?.style.setProperty('--dialog-viewport-height',`${viewport?.height??window.innerHeight}px`);el?.style.setProperty('--dialog-viewport-top',`${viewport?.offsetTop??0}px`);};fit();viewport?.addEventListener('resize',fit);viewport?.addEventListener('scroll',fit);window.addEventListener('resize',fit);return()=>{viewport?.removeEventListener('resize',fit);viewport?.removeEventListener('scroll',fit);window.removeEventListener('resize',fit);el?.close();};},[]);
  return <dialog ref={ref} className={wide?'dialog wide':'dialog'} onCancel={e=>{e.preventDefault();if(dismissible)onClose();}} onClick={e=>{const bounds=e.currentTarget.getBoundingClientRect();const outside=e.clientX<bounds.left||e.clientX>bounds.right||e.clientY<bounds.top||e.clientY>bounds.bottom;if(dismissible&&e.target===e.currentTarget&&outside)onClose();}}><header><div><h2>{title}</h2>{subtitle&&<p>{subtitle}</p>}</div><button className="icon-button" disabled={!dismissible} onClick={onClose} aria-label="Close dialog"><X size={20}/></button></header>{children}</dialog>;
}

export function ActionForm({action,data,onClose,onDone}:{action:Action;data:Snapshot;onClose:()=>void;onDone:()=>Promise<void>}) {
  const r=action.record||{}, kind=action.kind;
  const people=data.people.map(p=>option(p.id,p.name));
  const applications=data.applications.map(a=>option(a.id,`${a.reference} · ${data.ipos.find(i=>i.id===a.ipo_id)?.company}`));
  const dates:Field[]=[{name:'date',label:'Transaction date',type:'date',value:today()},{name:'reference',label:'Bank / document reference',hint:'A reference to the independently checked source.'}];
  let title='',description='',path='',method='POST', fields:Field[]=[];
  const options=(items:string[])=>items.map(v=>option(v));
  if(kind==='person') {
    title=r.id?'Edit participant':'Add a participant';path='/people'+(r.id?'/'+r.id:'');method=r.id?'PATCH':'POST';
    fields=[{name:'name',label:'Full name',value:r.name},{name:'phone',label:'Phone number',required:false,value:r.phone},{name:'status',label:'Profile status',options:options(['Active','Inactive']),value:r.status||'Active'},{name:'notes',label:'Internal notes',type:'textarea',required:false,value:r.notes}];
  } else if(kind==='ipo') {
    title=r.id?'Edit IPO':'Add an IPO';description='Paste an IPOji link to fill the details, or enter them yourself. Review before saving.';path='/ipos'+(r.id?'/'+r.id:'');method=r.id?'PATCH':'POST';
    fields=[{name:'company',label:'Company name',value:r.company},
      {name:'category',label:'Issue category',options:options(['','Mainboard','SME']).map(o=>o.value?o:option('','Select issue category')),value:r.category||'Mainboard'},
      ...['open_date','close_date','allotment_date','listing_date'].map(name=>({name,label:{open_date:'Opening date',close_date:'Closing date',allotment_date:'Allotment date',listing_date:'Listing date'}[name]!,type:'date',value:r[name]||'',hint:'Type DD/MM/YYYY or use the calendar button.'})),
      {name:'price_low',label:'Lower issue price (₹)',type:'number',step:'0.01',min:'0.01',value:r.price_low},{name:'price',label:'Upper issue price (₹)',type:'number',step:'0.01',min:'0.01',value:r.price},
      {name:'lot_size',label:'Shares per lot',type:'number',step:'1',min:'1',value:r.lot_size?.toString()},
      {name:'status',label:'Issue status',options:options(['Upcoming','Open','Closed','Allotment Pending','Allotted','Listed','Completed']),value:r.status||'Upcoming'},
      {name:'registrar',label:'Registrar',required:false,value:r.registrar},{name:'official_url',label:'Source / official URL (HTTPS)',type:'url',required:false,value:r.official_url},
      {name:'notes',label:'Notes / data source',type:'textarea',required:false,value:r.notes}];
  } else if(kind==='application') {
    title='Add an applicant';path='/applications';
    const issue=data.ipos.find(i=>i.id===r.ipo_id)||data.ipos[0];
    const applied=issue?(today()<issue.open_date?issue.open_date:today()>issue.close_date?issue.close_date:today()):today();
    fields=[{name:'ipo_id',label:'IPO',options:data.ipos.map(i=>option(i.id,i.company)),value:issue?.id},
      {name:'participant_id',label:'Applicant',options:people},
      {name:'holder_id',label:'Securities holder',options:people,advanced:true},
      {name:'beneficial_owner_id',label:'Beneficial owner',options:people,advanced:true},
      {name:'applied_date',label:'Applied on',type:'date',value:applied,advanced:true},
      {name:'lots',label:'Lots applied',type:'number',min:'1',step:'1',value:'1'},
      {name:'bid',label:'Price per share',type:'number',step:'0.01',min:'0.01',value:issue?.price},
      {name:'notes',label:'Notes',type:'textarea',required:false}];
  } else if(kind==='capital') {
    title='Record capital movement';description='Record a verified movement. Blocks and unblocks never move administrator cash.';path='/capital';
    fields=[{name:'kind',label:'Transaction type',options:options(['Opening Capital','Additional Capital','Advance to Participant','Unused Funds Returned','Capital Returned','Brokerage / Charges','Other Adjustment']),value:r.kind||'Advance to Participant'},
      {name:'amount',label:'Amount (₹)',type:'number',step:'0.01',min:'0.01'},
      {name:'participant_id',label:'Participant (for advances / returns)',options:[option('','Capital provider / no participant'),...people],required:false,value:r.participant_id||''},
      {name:'application_id',label:'Linked application (optional)',options:[option('','Not application-specific'),...applications],required:false},...dates,
      {name:'confirmed',label:'I have verified the actual payment or receipt',type:'confirmation'}];
  } else if(kind==='review') {
    title='Record professional review';description='Record the professional’s decision on funding, ownership and the profit/loss arrangement.';path=`/applications/${r.id}/review`;
    fields=[{name:'status',label:'Review outcome',options:options(['Approved','Pending','Rejected'])},{name:'reference',label:'Professional name and review reference'}, {name:'date',label:'Review date',type:'date',value:today()}];
  } else if(kind==='status') {
    title='Update application';description='Reported mandate blocks remain separate from actual bank debits.';path=`/applications/${r.id}/status`;
    const states:Row={'Draft':['Block Confirmed','Submitted','Rejected'],'Submitted':['Mandate Pending','Block Confirmed','Rejected'],'Mandate Pending':['Block Confirmed','Rejected'],'Block Confirmed':['Allotment Pending','Not Allotted','Rejected'],'Allotment Pending':['Not Allotted','Rejected']};
    fields=[{name:'status',label:'Next status',options:options(states[r.status]||[])},{name:'block_amount',label:'Confirmed blocked amount (₹)',type:'number',step:'0.01',value:r.amount||'0',hint:'Used only when recording Block Confirmed.'},{name:'reference',label:'Source / mandate reference'}];
  } else if(kind==='allotment') {
    title='Confirm allotment debit';description='Creates a holding and moves cost from advances to investments. Check the actual debit and share credit.';path=`/applications/${r.id}/allotment`;
    const issue=data.ipos.find(i=>i.id===r.ipo_id);
    const defaultShares=issue&&r.lots?String(Number(r.lots)*Number(issue.lot_size)):'';
    fields=[{name:'quantity',label:'Shares allotted',type:'number',step:'1',min:'1',value:defaultShares}, {name:'actual_debit',label:'Actual acquisition debit (₹)',type:'number',step:'0.01',min:'0.01',value:r.amount?String(r.amount):''},
      {name:'purchase_charges',label:'Additional purchase charges (₹)',type:'number',step:'0.01',min:'0',value:'0'},...dates,{name:'confirmed',label:'I have verified the bank debit and share quantity',type:'confirmation'}];
  } else if(kind==='unblock') {
    title='Record mandate unblock';description='This records release in the participant’s account. It does not record capital returned to the administrator.';path=`/applications/${r.id}/unblock`;fields=dates;
  } else if(kind==='sale') {
    title='Record a share sale';description='Average cost basis. Charges include brokerage and all actual taxes/transaction charges from your contract note.';path='/trades';
    fields=[{name:'application_id',label:'Allotted application',options:applications.filter(a=>data.investments.some(i=>i.application_id===a.value&&i.remaining_qty>0)),value:r.application_id},
      {name:'quantity',label:'Quantity sold',type:'number',step:'1',min:'1'},{name:'price',label:'Sale price per share (₹)',type:'number',step:'0.01',min:'0.01'},
      {name:'charges',label:'Fees & taxes (₹)',type:'number',step:'0.01',min:'0',value:'0'},...dates];
  } else if(kind==='receipt') {
    title='Confirm sale receipt';description=`Record the independent bank receipt of ${inr(r.net,2)}. Profit was already recognized on the trade.`;path=`/trades/${r.id}/receipt`;
    fields=[...dates,{name:'confirmed',label:'The net proceeds have actually reached the administrator’s account',type:'confirmation'}];
  } else if(kind==='settlement') {
    title='Record profit settlement';description='Payable is checked against both the application and the participant. Payment cannot exceed entitlement.';path='/settlements';
    fields=[{name:'application_id',label:'Application',options:applications,value:r.application_id},
      {name:'amount',label:'Profit payment (₹)',type:'number',step:'0.01',min:'0.01'},...dates,{name:'confirmed',label:'I have verified the actual payment to the participant',type:'confirmation'}];
  } else if(kind==='price') {
    title='Update market estimate';description='A manually entered estimate, with its observation time. This never changes realized profit.';path=`/investments/${r.id}/price`;
    fields=[{name:'price',label:'Last known market price (₹)',type:'number',step:'0.01',min:'0',value:r.market_price}, {name:'timestamp',label:'Observed at (your local time)',type:'datetime-local',value:new Date(Date.now()-new Date().getTimezoneOffset()*60000).toISOString().slice(0,16)}];
  } else if(kind==='reverse') {
    title='Reverse a journal';description='The original journal is retained. An equal and opposite entry will be posted.';path=`/journals/${r.id}/reverse`;
    fields=[...dates,{name:'reason',label:'Reason for correction',type:'textarea',hint:'At least 10 characters. Verify the correction against evidence. Reverse dependent payments and receipts before a trade; reverse trades before an allotment.'}];
  } else if(kind==='account') {
    title='Create participant login';description='Read-only access to this participant’s records and statements.';path='/participant-accounts';
    fields=[{name:'participant_id',label:'Participant',options:people,value:r.id},{name:'email',label:'Email address',type:'email'},{name:'password',label:'Initial password (8+ characters)',type:'password'}];
  }
  const dateLabels:Record<string,string>={sale:'Sold on',capital:'Money moved on',allotment:'Shares debited on',receipt:'Received on',settlement:'Paid on',unblock:'Unblocked on',reverse:'Correction date'};
  fields=fields.map(field=>({...field,label:field.name==='date'?(dateLabels[kind]||field.label):field.label,advanced:field.advanced||field.name==='notes'||(kind==='sale'&&field.name==='date')}));
  const [values,setValues]=useState<Row>(()=>Object.fromEntries(fields.map(f=>[f.name,f.value??(f.type==='checkbox'?false:f.options?.[0]?.value??'')])));
  const changeField=(name:string,value:unknown)=>setValues(previous=>{
    const next:Row={...previous,[name]:value};
    if(kind==='application'&&name==='participant_id'){next.holder_id=value;next.beneficial_owner_id=value;}
    if(kind==='application'&&name==='ipo_id'){
      const issue=data.ipos.find(i=>i.id===value);
      if(issue){next.bid=issue.price;next.applied_date=today()<issue.open_date?issue.open_date:today()>issue.close_date?issue.close_date:today();}
    }
    if(kind==='sale'&&name==='application_id')delete next.sale_split;
    if(kind==='sale'&&name==='date'&&next.sale_split)next.sale_split={...next.sale_split,confirmed:false};
    return next;
  });
  const needsSaleSplit=kind==='sale'&&data.investments.some(i=>i.application_id===values.application_id&&i.remaining_qty>0)&&!data.agreements.some(g=>g.application_id===values.application_id);
  const [importUrl,setImportUrl]=useState(''),[importing,setImporting]=useState(false),[importError,setImportError]=useState(''),[importResult,setImportResult]=useState<Row|null>(null);
  async function importIpo(){
    setImporting(true);setImportError('');setImportResult(null);
    try{
      const result=await api('/ipos/import-preview',{url:importUrl});
      const imported:Row=Object.fromEntries(['company','category','open_date','close_date','allotment_date','listing_date','price_low','price','lot_size','registrar'].map(key=>[key,result.fields[key]??'']));
      setValues(previous=>({...previous,...imported,status:result.fields.status||'Upcoming',official_url:result.source_url,notes:[String(previous.notes||'').split('\n').filter(line=>!/^Imported from https:\/\/www\.ipoji\.com\/ipo\/[a-z0-9-]+ on /.test(line)).join('\n'),`Imported from ${result.source_url} on ${result.fetched_at}. Review against the source before saving.`].filter(Boolean).join('\n')}));
      setImportResult(result);
    }catch(error){setImportError((error as Error).message);}finally{setImporting(false);}
  }
  const [key]=useState(()=>crypto.randomUUID());
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  async function submit(e:React.FormEvent){
    e.preventDefault();if(busy||importing)return;setError('');setBusy(true);
    try{
      const body:Row={...values};
      if(kind==='ipo')body.symbol=r.symbol||'';
      fields.filter(f=>f.type==='confirmation').forEach(f=>{body[f.name]=true;});
      for(const f of fields){if(f.type==='number' && ['lot_size','lots','quantity'].includes(f.name))body[f.name]=Number(body[f.name]);}
      if(kind==='sale'){delete body.sale_split;if(needsSaleSplit)body.agreement=saleAgreement(values.sale_split||{},values.date);}
      if(kind==='capital'){if(!body.participant_id)body.participant_id=null;if(!body.application_id)body.application_id=null;}
      if(kind==='price')body.timestamp=new Date(body.timestamp).toISOString();
      if(['capital','allotment','sale','settlement','receipt','reverse'].includes(kind))body.idempotency_key=key;
      await api(path,body,method); await onDone();onClose();
    }catch(e){setError((e as Error).message);}finally{setBusy(false);}
  }
  const renderField=(f:Field)=><label className={f.type==='textarea'||f.type==='checkbox'?'full':''} key={f.name}><span>{f.label}{f.required===false&&<small> Optional</small>}</span>{f.type==='date'?<EditableDate name={f.name} label={f.label} value={values[f.name]} disabled={busy||importing} onChange={value=>changeField(f.name,value)}/>:f.options?<select disabled={busy||importing} name={f.name} required={f.required!==false} value={values[f.name]} onChange={e=>changeField(f.name,e.target.value)}>{f.options.map(o=><option key={o.value} value={o.value}>{o.label}</option>)}</select>:f.type==='textarea'?<textarea disabled={busy||importing} placeholder={placeholder(f)} name={f.name} value={values[f.name]} onChange={e=>changeField(f.name,e.target.value)}/>:<input disabled={busy||importing} placeholder={placeholder(f)} name={f.name} type={f.type||'text'} required={f.required!==false} min={f.min} max={f.max} step={f.step} minLength={f.type==='password'?8:undefined} maxLength={f.type==='textarea'?5000:250} checked={f.type==='checkbox'?Boolean(values[f.name]):undefined} value={f.type==='checkbox'?undefined:values[f.name]} onChange={e=>changeField(f.name,f.type==='checkbox'?e.target.checked:e.target.value)}/>} {f.hint&&<small className="hint">{f.hint}</small>}</label>;
  return <Dialog title={title} subtitle={description} onClose={onClose} dismissible={!busy&&!importing}><form onSubmit={submit} onInvalid={event=>{const details=(event.target as HTMLElement).closest('details');if(details)details.open=true;}} className="entry-form" aria-busy={busy||importing}>{kind==='ipo'&&<section className="ipo-import" aria-label="Import IPO details"><h3>Start with an IPOji link</h3><p>Fill the issue details without looking up each field. Nothing is saved until you select Save record.</p><label>IPOji page link<input type="url" value={importUrl} disabled={busy||importing} placeholder="https://www.ipoji.com/ipo/company-ipo" onChange={event=>setImportUrl(event.target.value)} onKeyDown={event=>{if(event.key==='Enter'){event.preventDefault();if(importUrl.trim()&&!busy&&!importing)importIpo();}}}/></label><button type="button" className="button secondary" disabled={busy||importing||!importUrl.trim()} onClick={importIpo}>{importing&&<LoaderCircle className="spin" size={16}/>} {importing?'Fetching details...':'Fill from link'}</button>{importError&&<div className="error" role="alert">{importError}</div>}{importResult&&<div className="import-result" role="status"><p><strong>Details filled. Review and edit below.</strong> <a href={importResult.source_url} target="_blank" rel="noreferrer">View source</a></p>{importResult.warnings.map((warning:string)=><p key={warning}>{warning}</p>)}{importResult.missing_fields.length>0&&<p>Not available from the source: {importResult.missing_fields.map((name:string)=>fields.find(field=>field.name===name)?.label||name).join(', ')}. Please enter these below.</p>}</div>}</section>}<div className="form-fields">{fields.filter(f=>f.type!=='confirmation'&&!f.advanced).map(renderField)}</div>{fields.some(f=>f.advanced)&&<details className="form-more"><summary>{kind==='sale'?`Sold on ${dateLabel(values.date)} / change date`:'More details (optional)'}</summary><div className="form-fields">{fields.filter(f=>f.advanced).map(renderField)}</div></details>}{needsSaleSplit&&<SaleSplit value={values.sale_split||{}} onChange={split=>setValues(previous=>({...previous,sale_split:split}))} saleDate={values.date} disabled={busy}/>} {kind==='ipo'&&<p className="ipo-source-note">A short display label is generated automatically. You do not need the exchange symbol.</p>}{error&&<div className="error" role="alert"><Info size={18}/>{error}</div>}{fields.filter(f=>f.type==='confirmation').map(f=><p className="save-confirmation" key={f.name}>By saving, you confirm: {f.label.replace(/^I have verified /,'').replace(/^The /,'the ')}.</p>)}<footer><span><ShieldCheck size={15}/> Audited on save</span><button type="button" className="button secondary" disabled={busy||importing} onClick={onClose}>Cancel</button><button className="button primary" disabled={busy||importing}>{busy?<LoaderCircle className="spin" size={16}/>:null}{busy?'Saving…':fields.some(f=>f.type==='confirmation')?'Confirm and save':'Save record'}</button></footer></form></Dialog>;
}
