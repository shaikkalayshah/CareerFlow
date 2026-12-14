import React,{useState,useEffect} from 'react'
import {Dialog} from './ApplicationEditor'
import {localTime,calendarUrl} from './interviewDates'
const types=['Aptitude test','Coding assessment','Online assessment','Technical interview','HR interview','Managerial interview','Group discussion','System design interview','Recorded video interview','Final interview','Custom']
export function ChooseApplication({api,choose}){
 const [q,search]=useState(''),[rows,show]=useState([]),[offset,page]=useState(0),[error,warn]=useState('')
 useEffect(()=>{
  let live=true
  const timer=setTimeout(()=>api('/applications?limit=10&offset='+offset+'&q='+encodeURIComponent(q))
   .then(r=>{if(live){show(r);warn('')}}).catch(e=>{if(live)warn(e.message)}),200)
  return ()=>{live=false;clearTimeout(timer)}
 },[offset,q])
 return <div className="pick"><label>Choose an application<input type="search" value={q} maxLength={200} placeholder="Search company or role" onChange={e=>{search(e.target.value);page(0)}}/></label>
  {error&&<p role="alert">{error}</p>}
  {!rows.length&&<p>No matches yet. Add an application first or change your search.</p>}
  {rows.map(r=><button className="feed" type="button" key={r.id} onClick={()=>choose(r)}>
   {r.companyName} · {r.jobTitle} {r.sample?'(Sample)':''}<small>{r.reference||r.submittedOn||r.status}</small></button>)}
  <nav>{offset>0&&<button onClick={()=>page(offset-10)}>Previous</button>}{rows.total>offset+10&&<button onClick={()=>page(offset+10)}>Next</button>}</nav>
 </div>
}
export default function RoundEditor({api,row,zone,date,close,done}){
 const [form,set]=useState(()=>row.id?{...row,startsAt:localTime(row.startsAt,zone),leads:row.leads.join(', ')}:
  {...row,kind:'Technical interview',state:'Scheduled',startsAt:date+'T10:00',duration:60,leads:'1440, 60'})
 const [busy,wait]=useState(false),[error,warn]=useState('')
 const bind=key=>({name:key,value:form[key]??'',onChange:e=>set({...form,[key]:e.target.value})})
 async function submit(remove){
  if(busy)return
  if(remove&&!confirm('Permanently delete this round and its reminders?'))return
  const leads=form.leads.trim()?form.leads.split(',').map(v=>Number(v.trim())):[]
  if(!remove&&(leads.length>5||new Set(leads).size!==leads.length||leads.some(v=>!Number.isInteger(v)||v<1||v>10080))){
   warn('Enter up to five different whole minutes from 1 to 10080.');return
  }
  wait(true);warn('')
  try{
   const {applicationId,kind,startsAt,state}=form
   const body={applicationId,kind,startsAt,state,zone,duration:Number(form.duration),leads}
   for(const key of ['customTitle','meetingUrl','venue','result','feedback','notes'])body[key]=form[key]?.trim()||null
   const saved=await api('/interviews'+(row.id?'/'+row.id:''),remove?'DELETE':row.id?'PUT':'POST',remove?undefined:body,row.revision)
   done(saved)
  }catch(e){warn(e.code==='DUPLICATE_ROUND'?'This application already has that round type at this time.':e.message)}
  finally{wait(false)}
 }
 function google(){
  if(confirm('Open Google Calendar with the saved company, role, round name, time, venue and meeting link? Save any changes here first. You can review the draft before adding it.'))
   window.open(calendarUrl(row),'_blank','noopener,noreferrer')
 }
 return <Dialog title={row.id?'Interview details':'Schedule interview'} close={()=>{if(!busy)close()}}>
  {!form.applicationId?<ChooseApplication api={api} choose={r=>set({...form,applicationId:r.id,company:r.companyName,title:r.jobTitle})}/>:
  <form onSubmit={e=>{e.preventDefault();submit(false)}}>
   <strong>{form.company} · {form.title}</strong>
   <div className="pair">
    <label>Round type<select {...bind('kind')}>{types.map(t=><option key={t}>{t}</option>)}</select></label>
    <label>Round status<select {...bind('state')}>{['Scheduled','Completed','Cancelled'].map(t=><option key={t}>{t}</option>)}</select></label>
    {form.kind==='Custom'&&<label className="wide">Round name<input required maxLength={120} {...bind('customTitle')}/></label>}
    <label>Start · {zone}<input type="datetime-local" required {...bind('startsAt')}/></label>
    <label>Duration in minutes<input type="number" min="1" max="1440" required {...bind('duration')}/></label>
    <label>Meeting link<input type="url" pattern="https://.+" placeholder="https://" maxLength={2000} {...bind('meetingUrl')}/></label>
    <label>Venue<input maxLength={300} {...bind('venue')}/></label>
    <label>Interview result<input maxLength={120} {...bind('result')}/></label>
    <label>In-app alerts (minutes before)<input {...bind('leads')}/></label>
   </div>
   <small>Separate reminder times with commas. Leave blank to turn them off. Choose an unambiguous local time during daylight saving changes.</small>
   <label>Feedback<textarea maxLength={5000} {...bind('feedback')}/></label>
   <label>Personal notes<textarea maxLength={5000} {...bind('notes')}/></label>
   {row.id&&<nav><a className="secondary" href={'/api/v1/interviews/'+row.id+'/ics'}>Download ICS</a>
    {row.state!=='Cancelled'&&<button type="button" className="secondary" onClick={google}>Add to Google Calendar</button>}</nav>}
   <div className="dialog-actions">{error&&<p role="alert">{error}</p>}<nav>
    {row.id&&<button type="button" className="secondary" disabled={busy} onClick={()=>submit(true)}>Delete round</button>}
    <button type="button" className="secondary" disabled={busy} onClick={close}>Cancel</button>
    <button disabled={busy}>{busy?'Saving…':'Save round'}</button></nav></div>
  </form>}
 </Dialog>
}
