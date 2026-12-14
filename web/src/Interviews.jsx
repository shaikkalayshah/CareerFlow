import React,{useEffect,useState} from 'react'
import {Bell,CalendarDays,ChevronLeft,ChevronRight,Plus,Video} from 'lucide-react'
import {localTime,shiftMonth,monthDays,countdown} from './interviewDates'
import RoundEditor from './RoundEditor'
import './interviews.css'

const display=(value,zone)=>new Date(value).toLocaleString('en-GB',{timeZone:zone,day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'})
export function Reminders({api,zone,refresh,visit}){
 const [rows,show]=useState([]),[error,warn]=useState('')
 useEffect(()=>{
  let live=true
  api('/interviews/reminders').then(data=>{if(live){show(data);warn('')}}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[refresh])
 async function dismiss(id){
  try{await api('/interviews/reminders/'+id+'/read','POST');show(prev=>prev.filter(r=>r.id!==id))}
  catch(e){warn(e.message)}
 }
 return <>{error&&<p role="alert">{error}</p>}{rows.length>0&&<section className="remind" aria-label="Interview reminders"><h2><Bell/>Interview reminders</h2>
  {rows.map(r=><div key={r.id} className="spread"><button className="role" onClick={()=>visit(r.interviewId)}>{r.company} · {r.title} · {display(r.startsAt,zone)}</button>
   <small>{r.leadMinutes} min alert</small><button className="secondary" onClick={()=>dismiss(r.id)}>Dismiss</button></div>)}</section>}</>
}
export function NextInterview({api,zone,refresh,visit,total}){
 const [rows,show]=useState(null),[failed,fail]=useState(false)
 useEffect(()=>{
  let live=true
  api('/interviews?personal=true').then(data=>{if(live){show(data);fail(false)}}).catch(()=>{if(live){show(null);fail(true)}})
  return ()=>{live=false}
 },[refresh])
 const r=rows?.find(row=>!row.sample)
 return <section className="next-round spread"><div><h2><CalendarDays/>Next interview</h2><small>{total??'…'} upcoming · excluding samples</small>
  {r?<span>{r.company} · {r.customTitle||r.kind} · {display(r.startsAt,zone)} · {countdown(r.startsAt,Date.now())}</span>:
   <small>{rows?'No upcoming interviews.':failed?'Schedule unavailable. Try Refresh.':'Checking your schedule…'}</small>}</div>
  <button className="secondary" onClick={()=>visit(r?.id)}>View interviews</button></section>
}
export default function Interviews({api,zone,refresh,reload,initial}){
 const now=Date.now(),today=localTime(now,zone).slice(0,10)
 const [month,setMonth]=useState(today.slice(0,7)),[day,select]=useState(''),[rows,show]=useState([])
 const [mode,view]=useState('Calendar'),[round,edit]=useState(null),[error,warn]=useState(''),[note,tell]=useState('')
 const [busy,wait]=useState(true),[app,group]=useState(null)
 const query=app?'?applicationId='+app.applicationId:mode==='Upcoming'?'':'?month='+month
 useEffect(()=>{
  let live=true
  wait(true)
  api('/interviews'+query).then(data=>{if(live){show(data);warn('')}}).catch(e=>{if(live){warn(e.message);show([])}}).finally(()=>{if(live)wait(false)})
  return ()=>{live=false}
 },[query,refresh])
 useEffect(()=>{
  if(!initial)return
  let live=true
  api('/interviews/'+initial).then(r=>{if(live){edit(r);setMonth(localTime(r.startsAt,zone).slice(0,7))}}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[initial])
 const dated=rows.map(r=>({...r,local:localTime(r.startsAt,zone)}))
 const filtered=dated.filter(r=>app||mode==='Upcoming'||(mode==='Past'?Date.parse(r.startsAt)<now||r.state!=='Scheduled':!day||r.local.startsWith(day)))
 const change=m=>{setMonth(m);select('')}
 const schedule=r=>{tell('');edit(r?{applicationId:r.applicationId,company:r.company,title:r.title}:{})}
 async function open(id){
  try{tell('');edit(await api('/interviews/'+id))}
  catch(e){warn(e.message)}
 }
 function done(saved){
  edit(null);reload();warn('')
  if(saved){change(localTime(saved.startsAt,zone).slice(0,7));view('Calendar');tell('Round saved.')}
  else tell('Round deleted.')
 }
 return <>
  <div className="spread round-tools">
   <div className="switches">{['Calendar','Upcoming','Past'].map(m=><button key={m} aria-pressed={!app&&mode===m} onClick={()=>{group(null);view(m);select('')}}>{m}</button>)}</div>
   <button onClick={()=>schedule(app)}><Plus/>Schedule interview</button>
  </div>
  {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
  <div className={'agenda'+(app||mode!=='Calendar'?' solo':'')}>
   <section>
    {app?<div className="spread"><h2>All rounds · {app.company} · {app.title}</h2><button className="text-link" onClick={()=>group(null)}>Back</button></div>:mode==='Upcoming'?<h2>Next 10 scheduled rounds</h2>:
    <div className="spread"><button className="icon" aria-label="Previous month" onClick={()=>change(shiftMonth(month,-1))}><ChevronLeft/></button>
     <h2>{new Date(month+'-01T00:00:00Z').toLocaleDateString('en-GB',{timeZone:'UTC',month:'long',year:'numeric'})}</h2>
     <button className="icon" aria-label="Next month" onClick={()=>change(shiftMonth(month,1))}><ChevronRight/></button></div>}
    {!app&&mode==='Calendar'&&<>
     <div className="dates">{['Mo','Tu','We','Th','Fr','Sa','Su'].map(d=><small key={d}>{d}</small>)}
      {monthDays(month).map((d,i)=>{
       if(!d)return <span key={i}/>
       const count=dated.filter(r=>r.local.startsWith(d)).length
       return <button key={d} aria-label={d+' · '+count+' rounds'} aria-current={d===today?'date':undefined} aria-pressed={day===d} onClick={()=>select(day===d?'':d)}>{Number(d.slice(-2))}{count>0&&<b>{count}</b>}</button>
      })}</div>
     <div className="spread"><button className="text-link" onClick={()=>{setMonth(today.slice(0,7));select(today)}}>Today</button><button className="text-link" onClick={()=>select('')}>Show full month</button></div>
    </>}
    <small>Times in {zone}</small>
   </section>
   <section aria-busy={busy}>
    <h2>{day&&!app?day:'Interview rounds'} · {filtered.length}</h2>
    {busy&&!filtered.length?<p>Checking your schedule…</p>:!filtered.length&&<p>No rounds in this view.</p>}
    {filtered.map(r=><article className="round" key={r.id}>
     <div className="spread"><strong>{display(r.startsAt,zone)} · {r.duration} min</strong>
      <span className="pill green">{r.state==='Scheduled'&&Date.parse(r.startsAt)>now?countdown(r.startsAt,now):r.state}</span></div>
     <button className="role" onClick={()=>open(r.id)}>{r.customTitle||r.kind} · {r.company}</button>
     <small>{r.title}{r.sample?' · Sample':''}{r.venue?' · '+r.venue:''}</small>
     {r.result&&<p>Result · {r.result}</p>}
     <nav>{r.meetingUrl&&r.state==='Scheduled'&&<a href={r.meetingUrl} target="_blank" rel="noopener noreferrer" className="secondary"><Video/>Join</a>}
      {!app&&<button className="text-link" onClick={()=>group(r)}>All rounds</button>}
      <button className="text-link" onClick={()=>schedule(r)}>Add round</button></nav>
    </article>)}
   </section>
  </div>
  {round&&<RoundEditor {...{api,zone,done}} row={round} close={()=>edit(null)} date={day||today}/>}
 </>
}
