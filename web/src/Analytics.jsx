import React,{useState,useEffect} from 'react'
import {Target} from 'lucide-react'
import './outcomes.css'

const groups={companies:'Company',sources:'Source',resumes:'Resume version',skills:'Skills',weeks:'Week starting',months:'Month'}
const percentage=n=>n==null?'—':n+'%'
const days=n=>n==null?'—':n+' days'
function Breakdown({data}){
 const [group,choose]=useState('companies'),[offset,page]=useState(0)
 const rows=data[group]
 const skills=group==='skills'
 const fields=skills?[['count','Applications'],['share','Share',percentage]]:[
  ['submitted','Submitted'],['shortlisted','Shortlisted'],['interviewed','Interviews'],['offers','Offers'],['selected','Selected'],
  ['rejected','Rejected'],['success','Success',percentage],['interviewRate','Interview rate',percentage],['offerRate','Offer rate',percentage],
  ['responseDays','Avg. response',days],['responses','Responses']]
 const start=offset<rows.length?offset:0
 const periods=group==='weeks'||group==='months'
 const recent=periods?rows.slice(0,6).reverse():[]
 const peak=Math.max(1,...recent.map(r=>r.submitted))
 return <section><div className="spread"><h2>Application breakdown</h2>
  <label>Group by<select value={group} onChange={e=>{choose(e.target.value);page(0)}}>{Object.entries(groups).map(([k,label])=><option key={k} value={k}>{label}</option>)}</select></label></div>
  <p>{skills?'Skills are counted once per application from comma, semicolon or line-separated requirements.':group==='weeks'||group==='months'?'Outcomes are grouped by submission date. Only periods with submissions appear.':'Ordered by offers, then submissions. Compare sample sizes alongside percentages.'}</p>
  {recent.length>0&&<div className="periods" aria-label="Submissions in the latest active periods">
   {recent.map(r=><div key={r.label}><time dateTime={r.label}>{r.label}</time>
    <progress aria-label={'Submitted '+r.label} max={peak} value={r.submitted}/><b>{r.submitted}</b></div>)}
  </div>}
  {!rows.length?<p>No data for this selection.</p>:<div className="table-scroll" tabIndex={0} role="region" aria-label={groups[group]+' statistics'}>
   <table><thead><tr><th scope="col">{groups[group]}</th>{fields.map(([key,title])=><th scope="col" key={key}>{title}</th>)}</tr></thead>
   <tbody>{rows.slice(start,start+10).map(r=><tr key={r.label||r.skill}><th scope="row">{r.label||r.skill}</th>
    {fields.map(([key,,format])=><td key={key}>{format?format(r[key]):r[key]}</td>)}</tr>)}</tbody></table>
  </div>}
  {rows.length>10&&<nav className="pager"><button disabled={!start} onClick={()=>page(start-10)}>Previous</button>
   {start/10+1} / {Math.ceil(rows.length/10)}<button disabled={start+10>=rows.length} onClick={()=>page(start+10)}>Next</button></nav>}
 </section>
}
export default function Analytics({api,refresh,profile}){
 const [range,set]=useState({from:'',to:''}),[data,show]=useState(null),[error,warn]=useState('')
 const [loading,load]=useState(true)
 const invalid=range.from&&range.to&&range.from>range.to
 const query=new URLSearchParams(Object.entries(range).filter(([,v])=>v)).toString()
 useEffect(()=>{
  if(invalid)return
  let live=true
  load(true);warn('')
  const timer=setTimeout(()=>api('/analytics?'+query).then(d=>{if(live)show(d)}).catch(e=>{if(live)warn(e.message)}).finally(()=>{if(live)load(false)}),160)
  return ()=>{live=false;clearTimeout(timer)}
 },[query,refresh,invalid])
 const t=data?.total
 return <div className="insights">
  <div className="range">
   {['from','to'].map(k=><label key={k}>Submitted {k==='from'?'from':'through'}<input type="date" value={range[k]} onChange={e=>set({...range,[k]:e.target.value})}/></label>)}
   <button className="secondary" onClick={()=>set({from:'',to:''})}>All dates</button>
  </div>
  {invalid?<p role="alert">Choose an end date on or after the start date.</p>:error?<p role="alert">{error}</p>:!data?<p role="status">Calculating outcomes…</p>:
   <div aria-busy={loading}>
    <section className="insight-goal"><div className="spread"><h2><Target/>This week · {data.weekly} of {data.goal} submitted</h2>
     <button className="secondary" onClick={profile}>Edit weekly goal</button></div>
     <progress aria-label="Current weekly goal" value={data.weekly} max={data.goal}/><small>{percentage(data.progress)} · Current week, independent of the submission filter</small>
    </section>
    {!t.submitted&&<p>No submitted applications in this date range. Samples, deleted records and unsubmitted roles are excluded.</p>}
    <div className="insight-cards">
     {[
      ['Submitted',t.submitted,t.active+' active'],['Application success',percentage(t.success),t.offers+' offers / '+t.submitted+' submissions'],
      ['Interview conversion',percentage(t.interviewRate),t.interviewed+' interviewed / '+t.submitted+' submissions'],
      ['Offer conversion',percentage(t.offerRate),t.offers+' offers / '+t.interviewed+' interviewed'],
      ['Average response',days(t.responseDays),t.responses+' recorded first responses'],
      ['Shortlisted',t.shortlisted,'Reached shortlist'],['Selected',t.selected,'Accepted or joined'],['Rejected',t.rejected,'Current status']
     ].map(([name,value,detail])=><section key={name}><small>{name}</small><strong>{value}</strong><small>{detail}</small></section>)}
    </div>
    <p>Each application counts once per milestone. Direct offers can lift offer conversion above 100%. A dash indicates unavailable data. Set the first employer response date in application details to measure response time.</p>
    <Breakdown data={data}/>
   </div>}
 </div>
}
