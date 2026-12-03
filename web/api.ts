export type Row = Record<string, any>;
export type Snapshot = {demo:boolean; as_of:string; user:Row; kpis:Row; people:Row[]; ipos:Row[]; applications:Row[]; agreements:Row[]; investments:Row[]; trades:Row[]; allocations:Row[]; settlements:Row[]; journals:Row[]; activity:Row[]; notifications:Row[]; reconciliation:Row; monthly:Row[]};

let refreshing:Promise<Response>|null=null;
export async function api(path:string, body?:unknown, method?:string):Promise<any> {
  const run = () => fetch('/api/v1'+path, {method:method || (body === undefined ? 'GET':'POST'),credentials:'include',
    headers:{'X-Requested-With':'IPO-Ledger',...(body instanceof FormData ? {} : {'Content-Type':'application/json'})},
    body:body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body)});
  let response=await run();
  if(response.status===401 && !path.startsWith('/auth/')) {
    if(!refreshing)refreshing=fetch('/api/v1/auth/refresh',{method:'POST',credentials:'include',headers:{'X-Requested-With':'IPO-Ledger'}}).finally(()=>{refreshing=null;});
    const refreshed=await refreshing;
    if(refreshed.ok) response=await run();
  }
  if(!response.ok){
    const error=await response.json().catch(()=>({detail:response.statusText}));
    const detail=Array.isArray(error.detail) ? error.detail.map((e:Row)=>`${e.loc?.slice(1).join(' ')}: ${e.msg}`).join('; ') : error.detail;
    throw Object.assign(new Error(detail || 'Request failed'),{status:response.status});
  }
  return response.json();
}

export const minor=(value:unknown):bigint=>{const text=typeof value==='number'?value.toFixed(2):String(value??'0');const match=text.match(/^(-?)(\d+)(?:\.(\d*))?$/);if(!match)return 0n;return (match[1]? -1n:1n)*(BigInt(match[2])*100n+BigInt((match[3]||'').padEnd(2,'0').slice(0,2)));};
export const decimal=(value:bigint)=>`${value<0n?'-':''}${(value<0n?-value:value)/100n}.${((value<0n?-value:value)%100n).toString().padStart(2,'0')}`;
export const sumMoney=(rows:Row[],field:string)=>decimal(rows.reduce((total,row)=>total+minor(row[field]),0n));
export const addMoney=(...values:unknown[])=>decimal(values.reduce<bigint>((total,value)=>total+minor(value),0n));
export const timesMoney=(value:unknown,quantity:number)=>decimal(minor(value)*BigInt(quantity));
export const percentReturn=(profit:unknown,cost:unknown)=>{const denominator=minor(cost);if(denominator<=0n)return '—';const value=minor(profit),abs=value<0n?-value:value;return (value<0n?'-':'')+decimal((abs*10000n+denominator/2n)/denominator)+'%';};
export const marketPnl=(holding:Row)=>holding.market_price===null?null:decimal(minor(holding.market_price)*BigInt(holding.remaining_qty)-minor(holding.remaining_cost));
export const inr=(value:unknown,decimals=0)=> {if(value===null||value===undefined)return '—';const amount=minor(value),abs=amount<0n?-amount:amount;const whole=decimals?(abs/100n):(abs+50n)/100n;return `${amount<0n?'-':''}₹${new Intl.NumberFormat('en-IN').format(whole)}${decimals?'.'+(abs%100n).toString().padStart(2,'0'):''}`;};
export const num=(value:unknown)=>Number(value||0);
export const dateLabel=(value:string,options:Intl.DateTimeFormatOptions={day:'numeric',month:'short'})=>value ? new Date(value.length===10?value+'T12:00:00+05:30':value).toLocaleDateString('en-IN',{...options,timeZone:'Asia/Kolkata'}) : '—';
export const today=()=>new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Kolkata',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());
export const initials=(name:string)=>name.split(' ').slice(0,2).map(x=>x[0]).join('');
