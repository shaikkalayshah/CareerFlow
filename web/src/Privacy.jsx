import React,{useState,useEffect} from 'react'
import {CodeField} from './Security'

export default function Privacy({api,back}){
 const [action,choose]=useState('export'),[needsCode,requireCode]=useState(null)
 const [error,warn]=useState(''),[busy,wait]=useState(false),[notice,say]=useState('')
 useEffect(()=>{api('/security').then(s=>requireCode(s.enabled)).catch(e=>warn(e.message))},[])
 const deleting=action==='delete'
 async function submit(e){
  e.preventDefault()
  if(busy||needsCode===null)return
  const form=e.currentTarget, proof=Object.fromEntries(new FormData(form))
  if(deleting&&!confirm('Permanently delete your CareerFlow account and all its stored records?'))return
  wait(true);warn('');say('')
  try{
   const data=await api('/security/'+action,'POST',proof)
   if(deleting){location.replace('/#deleted');location.reload();return}
   const url=URL.createObjectURL(new Blob([JSON.stringify(data,null,2)],{type:'application/json'}))
   const link=document.createElement('a')
   link.download='careerflow-data.json';link.href=url;link.click()
   setTimeout(()=>URL.revokeObjectURL(url),2000)
   form.reset();say('Download requested. Keep the exported file private.')
  }catch(e){warn(e.message)}finally{wait(false)}
 }
 return <>
  <h1>Data and privacy</h1>
  <nav><button className="secondary" onClick={back}>Back to applications</button></nav>
  <section><h2>Manage your account data</h2>
   <div className="choices">{['export','delete'].map(a=><button key={a} disabled={busy} aria-pressed={a===action}
    onClick={()=>{choose(a);warn('');say('')}}>{a==='export'?'Download data':'Delete account'}</button>)}</div>
   <form onSubmit={submit} key={action}>
    <p>{deleting?'Deletion is immediate and permanent. Your profile, applications, recycle bin, history, linked accounts and login records will be removed. Download any data you need first.':'Download your profile, applications, timeline, offers, ratings, comparison weights, practice answers, assistant history, notifications and their settings, test results, resume metadata and account activity as JSON. Download private PDFs separately from Resumes before deleting your account. Passwords and authentication secrets are excluded.'}</p>
    <label>Current password<input type="password" name="password" autoComplete="current-password" required/></label>
    {needsCode&&<CodeField/>}
    {deleting&&<label>Type DELETE to confirm<input name="confirmation" autoComplete="off" pattern="DELETE" required/></label>}
    {error&&<p role="alert">{error}</p>}{notice&&<p role="status">{notice}</p>}
    <button disabled={busy||needsCode===null} className={deleting?'danger':''}>{deleting?'Permanently delete account':'Download JSON'}</button>
   </form>
  </section>
 </>
}

export function Alerts({alerts,dismiss,review,timezone}){
 if(!alerts.length)return null
 return <section className="warning"><h2>Sign-in from an unfamiliar browser</h2>
  <p>Clearing cookies can also trigger this alert. If you don’t recognize a sign-in, revoke the session and reset your password.</p>
  {alerts.map(a=><div className="alertRow" key={a.id}><time dateTime={a.createdAt}>{new Date(a.createdAt).toLocaleString(undefined,{timeZone:timezone,timeZoneName:'short'})}</time>
   <button className="secondary" onClick={()=>dismiss(a.id)}>Dismiss</button></div>)}
  <button onClick={review}>Review sessions</button>
 </section>
}

export function Tour({finish}){
 const [n,step]=useState(0)
 const tips=[
  ['Track a role','Choose Add application to save a listing or record a submission. Select a job title to edit the record or open its Timeline.'],
  ['Find your records','Search by company or job title. The recycle bin keeps deleted applications available for 30 days.'],
  ['Protect your account','Use Security to set up an authenticator, Sessions to review logins, and Privacy to download your data.']
 ]
 return <section className="tour"><span className="eyebrow">Workspace tour · {n+1} of 3</span>
  <h2>{tips[n][0]}</h2><p>{tips[n][1]}</p>
  <nav>{n>0&&<button onClick={()=>step(n-1)}>Previous</button>}
   {n<2?<><button onClick={()=>step(n+1)}>Next tip</button><button className="secondary" onClick={finish}>Skip tour</button></>:<button onClick={finish}>Finish tour</button>}</nav></section>
}
