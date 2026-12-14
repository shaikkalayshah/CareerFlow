import React,{useState} from 'react'
import {Dialog} from './ApplicationEditor'
import {ChooseApplication} from './RoundEditor'
import {currencies,modes} from './pipeline'
import {criteria,money,annual,amountInput,mark} from './offerMath'

const fields={ctc:'Total compensation (CTC)',base:'Fixed base pay',bonus:'Potential bonus',deductions:'Estimated deductions'}
function MoneyFields({form,update,calculator=false}){
 function units(lpa){
  const values={lpa}
  for(const k of Object.keys(fields))values[k]=amountInput(annual(form[k],form.lpa),lpa)
  return values
 }
 return <>
  <div className="pair">
   <label>Currency<select name="currency" value={form.currency} onChange={e=>update({...units(false),currency:e.target.value})}>
    {currencies.map(c=><option key={c}>{c}</option>)}</select></label>
   {form.currency==='INR'&&<label>Annual units<select name="units" value={form.lpa?'LPA':'INR'} onChange={e=>update(units(e.target.value==='LPA'))}>
    <option value="INR">Rupees</option><option value="LPA">Lakhs per annum</option></select></label>}
  </div>
  <small>All amounts are annual. {form.lpa?'1 LPA = ₹1,00,000. ':''}Changing currency does not convert amounts.</small>
  <div className="pair">{Object.entries(fields).filter(([k])=>!calculator||['base','deductions'].includes(k)).map(([k,label])=>
   <label key={k}>{label} ({form.lpa?'LPA':form.currency})<input type="number" name={k} min="0" max={form.lpa?'99999999.9999999':'9999999999999.99'} step={form.lpa?'0.0000001':'0.01'} required={calculator||k==='base'||k==='ctc'} value={form[k]??''} onChange={e=>update({[k]:e.target.value})}/></label>)}</div>
  <small>Estimated take-home uses fixed base pay minus your deductions. Excludes bonuses and benefits. Enter your own estimate for taxes and other deductions. No tax rules are applied.</small>
 </>
}
export function Salary({api,currency}){
 const [form,set]=useState({currency,lpa:false}),[result,show]=useState(null),[error,warn]=useState(''),[busy,wait]=useState(false)
 function update(patch){set({...form,...patch});show(null);warn('')}
 async function calculate(e){
  e.preventDefault()
  const base=annual(form.base,form.lpa),deductions=annual(form.deductions,form.lpa)
  if(deductions>base){warn('Deductions cannot exceed fixed base pay.');return}
  wait(true);warn('')
  try{show(await api('/salary','POST',{currency:form.currency,base,deductions}))}
  catch(e){warn(e.message)}finally{wait(false)}
 }
 return <section><h2>Take-home calculator</h2><form onSubmit={calculate}>
  <fieldset disabled={busy}><MoneyFields {...{form,update}} calculator/></fieldset>
  {error&&<p role="alert">{error}</p>}<button disabled={busy}>Estimate take-home</button>
  {result&&<div role="status"><strong>{money(result.monthly,result.currency)} estimated per month</strong>
   <p>{money(result.annual,result.currency)} estimated per year</p></div>}
 </form></section>
}
export function OfferEditor({api,record,currency,close,done}){
 const [form,set]=useState({currency,workMode:'Hybrid',ratings:{},lpa:false,...record})
 const [picking,pick]=useState(false),[busy,wait]=useState(false),[error,warn]=useState('')
 function update(patch){set({...form,...patch});warn('')}
 const bind=key=>({name:key,value:form[key]??'',onChange:e=>update({[key]:e.target.value})})
 function link(r){
  if(r.sample||!r.submittedOn){warn('Choose a submitted application outside the sample set.');return}
  update({applicationId:r.id,company:r.companyName,title:r.jobTitle,location:r.location||form.location,workMode:r.workMode||form.workMode})
  pick(false)
 }
 async function save(e){
  e.preventDefault()
  if(busy)return
  const body={ratings:form.ratings}
  for(const k of ['company','title','currency','benefits','location','relocation','workMode','deadline','applicationId'])body[k]=form[k]||null
  for(const k of Object.keys(fields))body[k]=annual(form[k],form.lpa)
  if(body.ctc<=0||body.ctc<body.base){warn('CTC must be positive and at least the fixed base pay.');return}
  if(body.deductions>body.base){warn('Deductions cannot exceed fixed base pay.');return}
  wait(true);warn('')
  try{
   await api('/offers'+(form.id?'/'+form.id:''),form.id?'PUT':'POST',body,form.revision)
   done(form.id?'Offer updated.':'Offer added.')
  }catch(e){warn(e.message)}finally{wait(false)}
 }
 return <Dialog title={form.id?'Edit offer':'Add offer'} close={()=>{if(!busy)close()}}>
  {picking?<div className="link-offer"><button className="text-link" onClick={()=>{warn('');pick(false)}}>Back to offer</button>
   {error&&<p role="alert">{error}</p>}<ChooseApplication api={api} choose={link}/></div>:
   <form onSubmit={save}>
    <nav>{form.applicationId?<><span className="pill green">Application linked</span><button type="button" className="secondary" onClick={()=>update({applicationId:null})}>Unlink</button></>:
     <button type="button" className="secondary" onClick={()=>pick(true)}>Link submitted application</button>}</nav>
    <small>Linked offers count once per submitted application in your analytics. Adding an offer leaves your application status unchanged.</small>
    <div className="pair">
     <label>Company<input required maxLength={160} {...bind('company')}/></label>
     <label>Job title<input required maxLength={180} {...bind('title')}/></label>
     <label>Location<input maxLength={160} {...bind('location')}/></label>
     <label>Work mode<select {...bind('workMode')}>{modes.map(m=><option key={m}>{m}</option>)}</select></label>
     <label>Acceptance deadline<input type="date" {...bind('deadline')}/></label>
     <label>Relocation<input maxLength={1000} {...bind('relocation')}/></label>
    </div>
    <MoneyFields {...{form,update}}/>
    <label>Benefits<textarea maxLength={3000} {...bind('benefits')}/></label>
    <fieldset><legend>Your ratings</legend>
     <small>Rate each criterion from 1 (poor fit) to 5 (excellent fit). Leave unknowns blank. A score requires all criteria with positive weights.</small>
     <div className="pair">{Object.entries(criteria).map(([key,label])=><label key={key}>{label}
      <select name={key} value={form.ratings[key]??''} onChange={e=>{
       const ratings={...form.ratings}
       if(e.target.value)ratings[key]=Number(e.target.value)
       else delete ratings[key]
       update({ratings})
      }}><option value="">Not rated</option>{[1,2,3,4,5].map(n=><option key={n}>{n}</option>)}</select>
     </label>)}</div>
    </fieldset>
    <div className="dialog-actions">{error&&<p role="alert">{error}</p>}<nav>
     <button type="button" disabled={busy} className="secondary" onClick={close}>Cancel</button>
     <button disabled={busy}>{busy?'Saving…':'Save offer'}</button>
    </nav></div>
   </form>}
 </Dialog>
}
export function Weights({weights,api,close,done}){
 const [values,set]=useState(weights),[error,warn]=useState(''),[busy,wait]=useState(false)
 const total=Object.values(values).reduce((a,b)=>a+Number(b),0)
 async function save(e){
  e.preventDefault()
  wait(true)
  try{await api('/offers/weights','PUT',{weights:Object.fromEntries(Object.entries(values).map(([k,v])=>[k,Number(v)]))});done('Comparison weights saved.')}
  catch(e){warn(e.message)}finally{wait(false)}
 }
 return <Dialog title="Comparison weights" close={()=>{if(!busy)close()}}><form onSubmit={save}>
  <p>Enter a weight from 0 to 100 for each criterion. Zero excludes it. The total is normalized automatically.</p>
  <div className="pair">{Object.entries(criteria).map(([k,label])=><label key={k}>{label}
   <input name={k} required type="number" min="0" max="100" value={values[k]} onChange={e=>set({...values,[k]:e.target.value})}/></label>)}</div>
  <small>Weighted score = 100 × sum of rating × weight ÷ (5 × total weight). Total weight is {total}.</small>
  {error&&<p role="alert">{error}</p>}{!total&&<p role="alert">Enter at least one positive weight.</p>}
  <button disabled={!total||busy}>Save weights</button>
 </form></Dialog>
}
export function Comparison({data,close}){
 const rows=data.items
 const facts=[['Score',r=>mark(r.score)],['Annual CTC',r=>money(r.ctc,r.currency)],['Annual base',r=>money(r.base,r.currency)],
  ['Potential bonus',r=>money(r.bonus,r.currency)],['Annual deductions',r=>money(r.deductions,r.currency)],
  ['Est. monthly take-home',r=>money(r.estimate?.monthly,r.currency)],['Est. annual take-home',r=>money(r.estimate?.annual,r.currency)],
  ['Benefits',r=>r.benefits],['Location',r=>r.location],['Relocation',r=>r.relocation],['Work mode',r=>r.workMode],['Accept by',r=>r.deadline],
  ...Object.entries(criteria).map(([key,label])=>[label+' · weight '+data.weights[key],r=>r.ratings[key]?r.ratings[key]+' / 5':null])]
 return <Dialog title="Compare offers" close={close}><div className="compare-pad">
  <p>Scores use your ratings and weights. Amounts stay in their original currencies. Take-home estimates exclude bonuses and use your entered deductions.</p>
  <div className="table-scroll" tabIndex={0} role="region" aria-label="Offer comparison"><table>
   <thead><tr><th>Offer</th>{rows.map(r=><th key={r.id} scope="col">{r.company}<small>{r.title}</small></th>)}</tr></thead>
   <tbody>{facts.map(([label,read])=><tr key={label}><th scope="row">{label}</th>{rows.map(r=><td key={r.id}>{read(r)||'—'}</td>)}</tr>)}</tbody>
  </table></div>
 </div></Dialog>
}
