import React,{useState,useEffect} from 'react'
import {createRoot} from 'react-dom/client'
import '@fontsource-variable/inter'
import './account.css'
import Profile from './Profile'
import Privacy,{Alerts,Tour} from './Privacy'
import Security,{CodeField,Providers} from './Security'

const statuses='Saved|Applied|Under Review|Shortlisted|Assessment|Interview|HR Discussion|Offer Received|Offer Accepted|Joined|Rejected|Withdrawn|On Hold|Offer Declined|No Response'.split('|')
async function api(route,method='GET',payload,revision){
 const headers={}
 if(method!=='GET'){
  const csrf=await api('/csrf')
  headers[csrf.headerName]=csrf.token
 }
 const login=route==='/auth/login'
 if(payload)headers['Content-Type']=login?'application/x-www-form-urlencoded':'application/json'
 if(revision)headers['If-Match']=String(revision)
 const response=await fetch('/api/v1'+route,{method,headers,body:login?new URLSearchParams(payload):JSON.stringify(payload),cache:'no-store'})
 if(login&&response.status===202)return {challenge:true}
 if(!response.ok)throw new Error(({400:['/auth/reset','/auth/verify'].includes(route)?'Check your code and any new password. Request a fresh code if yours has expired.':'Check the required fields and dates.',429:'Too many attempts. Wait one minute before trying again.',503:'This service is unavailable. Check the server configuration.',401:route==='/sessions/challenge'?'Code invalid, expired or already used. Try a fresh code or sign in again.':'Check your password and any required code.',403:'Session expired. Reload the page.',404:'This record is unavailable.',409:'A matching record already exists.',412:'A newer version is available. Reload before editing.'})[response.status]||'Request failed. Try again.')
 const text=await response.text()
 return text?JSON.parse(text):null
}
function Field({name,label,value,type='text',required=true,...props}){
 return <label>{label}<input name={name} defaultValue={value??''} type={type} required={required} {...props}/></label>
}
function Workspace(){
 const [alerts,notify]=useState([]),[tour,showTour]=useState(false)
 const [providers,setProviders]=useState([])
 const [sessions,devices]=useState([]),[notice,message]=useState('')
 const change=(next,text='')=>{set(next);warn('');message(text)}
 const [me,user]=useState(null),[mode,set]=useState('loading'),[error,warn]=useState(''),[rows,list]=useState([]),[record,edit]=useState({}),[trash,bin]=useState(false),[events,history]=useState([]),[query,search]=useState(''),[offset,page]=useState(0)
 const run=async action=>{warn('');try{await action()}catch(e){warn(e.message)}}
 async function load(q='',deleted=false,n=0){
  const data=await api('/applications?limit=20&offset='+n+'&trash='+deleted+'&q='+encodeURIComponent(q))
  list(data);bin(deleted);page(n);search(q);set('workspace')
 }
 useEffect(()=>{
  if(!me)return
  const refresh=()=>api('/me/alerts').then(notify).catch(()=>{})
  window.addEventListener('focus',refresh)
  return ()=>window.removeEventListener('focus',refresh)
 },[me])
 const review=()=>run(async()=>{devices(await api('/sessions'));change('sessions')})
 async function samples(remove){
  if(remove&&!confirm('Remove every sample application, including edited and recycled samples? Your own applications will stay.'))return
  await api('/me/samples',remove?'DELETE':'POST')
  await load()
  message(remove?'Samples removed.':'Sample applications are available.')
 }
 async function saveProfile(values,includeSamples){
  const fresh=!me.onboarded
  const saved=await api('/me','PUT',values)
  let summary='Profile saved.'
  if(includeSamples){
   try{await api('/me/samples','POST')}
   catch{summary='Profile saved. Could not add samples. Try again in Workspace guide.'}
  }
  user(saved);await load();showTour(fresh)
  message(summary)
 }
 useEffect(()=>{document.documentElement.dataset.theme=me?.theme||'system'},[me])
 async function resume(){
  const profile=await api('/me');user(profile)
  notify(await api('/me/alerts'))
  if(profile.onboarded)await load()
  else set('profile')
 }
 useEffect(()=>{
  api('/auth/providers').then(setProviders).catch(()=>setProviders([]))
  const hash=location.hash
  if(hash)window.history.replaceState(null,'',location.pathname)
  if(hash==='#challenge'){change('challenge');return}
  if(hash==='#deleted')message('Your CareerFlow account has been deleted.')
  if(hash==='#linked')message('Provider connected. Sign in to continue.')
  if(hash==='#provider-error')warn('Provider sign-in failed. Sign in with your password to check your linked accounts.')
  resume().catch(()=>set('login'))
 },[])
 function submit(event){
  event.preventDefault()
  const data=Object.fromEntries(new FormData(event.currentTarget))
  run(async()=>{
   if(['register','forgot','resend','verify','reset'].includes(mode)){
    if(data.token)data.token=data.token.trim()
    await api('/auth/'+mode,'POST',data)
    if(mode==='verify'||mode==='reset')change('login',mode==='verify'?'Email verified. Sign in to continue.':'Password updated. Sign in again on each device.')
    else change(mode==='forgot'?'reset':'verify','If eligible, your code is in the local test mailbox. Wait one minute between requests.')
    return
   }
   if(mode==='login'){
    message('')
    const result=await api('/auth/login','POST',data)
    if(result?.challenge){change('challenge');return}
    await resume();return
   }
   if(mode==='challenge'){await api('/sessions/challenge','POST',data);await resume();return}
   if(mode==='edit'){
    data.submittedOn=data.submittedOn||null
    await api('/applications'+(record.id?'/'+record.id:''),record.id?'PUT':'POST',data,record.revision)
    await load()
   }
  })
 }
 return <main><header><b>CareerFlow</b>{me?.photo&&<img className="avatar" src={me.photo} alt="Your profile"/>}{me&&<button onClick={()=>run(async()=>{await api('/auth/logout','POST');location.reload()})}>Sign out</button>}</header>
 <p>Development workspace · Use test data only</p>
 {notice&&<p role="status">{notice}</p>}
 {error&&<p role="alert">{error}</p>}
 {mode==='login'&&<Providers providers={providers}/>}
 {mode==='challenge'&&<form key="challenge" onSubmit={submit}><h1>Verify sign-in</h1><p>Enter a fresh code within five minutes. If you just enabled two-factor authentication, wait for the next code.</p><CodeField/><button>Verify</button><button type="button" onClick={()=>change('login')}>Return to sign in</button></form>}
 {mode==='security'&&<Security api={api} providers={providers} back={()=>change('workspace')}/>}
 {mode==='loading'&&<p>Loading…</p>}
 {['login','register','verify','resend','forgot','reset'].includes(mode)&&<form key={mode} onSubmit={submit}>
 <h1>{{login:'Sign in',register:'Create an account',verify:'Verify your email',resend:'Request a verification code',forgot:'Forgot your password?',reset:'Choose a new password'}[mode]}</h1>
 {mode==='register'&&<Field name="name" label="Name" autoComplete="name"/>}
 {['register','resend','forgot'].includes(mode)&&<p>Development only. The server writes codes to its local test mailbox. No email will be sent.</p>}
 {['login','register','resend','forgot'].includes(mode)&&<Field name="email" type="email" label="Email" autoComplete="email"/>}
 {['reset','verify'].includes(mode)&&<><p>Paste the code from the latest test message. It expires in {mode==='reset'?'15 minutes':'24 hours'}.</p><Field name="token" label="One-time code" autoComplete="one-time-code" spellCheck="false"/></>}
 {['login','register','reset'].includes(mode)&&<Field name="password" type="password" label={mode==='login'?'Password':'Password (12–72 characters, up to 72 bytes)'} autoComplete={mode==='login'?'current-password':'new-password'} minLength={12} maxLength={72}/>}
 {mode==='login'&&<label className="check"><input type="checkbox" name="remember" value="true"/>Remember me on this device for up to 7 days</label>}
 <button>{{login:'Sign in',register:'Create account',verify:'Verify code',resend:'Request code',forgot:'Request reset code',reset:'Reset password'}[mode]}</button>
 <nav>{mode==='login'?<><button type="button" onClick={()=>change('register')}>Register</button><button type="button" onClick={()=>change('forgot')}>Forgot password?</button><button type="button" onClick={()=>change('verify')}>Verify email</button></>:<button type="button" onClick={()=>change('login')}>Back to sign in</button>}
 {mode==='verify'&&<button type="button" onClick={()=>change('resend')}>Resend code</button>}
 {mode==='reset'&&<button type="button" onClick={()=>change('forgot')}>Request another code</button>}
 {mode==='forgot'&&<button type="button" onClick={()=>change('reset')}>I have a code</button>}</nav></form>}
 {mode==='sessions'&&<><h1>Active sessions</h1><button onClick={()=>change('workspace')}>Back to applications</button>
 {sessions.map(s=><section key={s.id}><h2>{s.currentSession?'This session':'Other session'}</h2><p>{s.remembered?'Remembered browser · ':''}Started {new Date(s.startedAt).toLocaleString(undefined,{timeZone:me.timezone})}</p><p>Expires {new Date(s.expiresAt).toLocaleString(undefined,{timeZone:me.timezone})}</p>
 {!s.currentSession&&<button onClick={()=>run(async()=>{if(!confirm('Sign out this session?'))return;await api('/sessions/'+s.id,'DELETE');devices(await api('/sessions'))})}>Sign out this session</button>}</section>)}</>}
 {mode==='profile'&&<Profile me={me} save={saveProfile} back={()=>change('workspace')}/>}
 {mode==='privacy'&&<Privacy api={api} back={()=>change('workspace')}/>}
 {mode==='workspace'&&<><h1>{trash?'Recycle bin':'Welcome, '+me.name}</h1><p>{me.preferredRole} · Weekly target {me.weeklyGoal}</p>
 <nav><button onClick={()=>{edit({});history([]);set('edit')}}>Add application</button><button onClick={()=>set('profile')}>Profile</button><button onClick={()=>change('security')}>Security</button><button onClick={review}>Sessions</button><button onClick={()=>change('privacy')}>Privacy</button><button onClick={()=>run(()=>load('',!trash))}>{trash?'Applications':'Recycle bin'}</button></nav>
 <Alerts alerts={alerts} timezone={me.timezone} review={review} dismiss={id=>run(async()=>{await api('/me/alerts/'+id+'/read','POST');notify(await api('/me/alerts'))})}/>
 {tour&&<Tour finish={()=>showTour(false)}/>}
 <details><summary>Workspace guide and sample data</summary><p>Sample records are fictional. Removing them also deletes any edits you made to those examples.</p>
 <nav><button onClick={()=>showTour(true)}>Start tour</button><button onClick={()=>run(()=>samples(false))}>Add samples</button><button className="secondary" onClick={()=>run(()=>samples(true))}>Remove samples</button></nav></details>
 <form onSubmit={e=>{e.preventDefault();run(()=>load(e.target.query.value,trash))}}><Field name="query" label="Company or role" required={false} value={query}/><button>Search</button></form>
 {!rows.length&&<p>No results on this page.</p>}
 {rows.map(r=><section key={r.id}><h2>{r.sample&&<span className="eyebrow">Sample · </span>}{r.jobTitle} · {r.companyName}</h2><p>{r.status} · {r.submittedOn||'Unsubmitted'}</p>
 {trash?<button onClick={()=>run(async()=>{await api('/trash/'+r.id+'/restore','POST');await load()})}>Restore</button>:<nav><button onClick={()=>run(async()=>{history(await api('/applications/'+r.id+'/history'));edit(r);set('edit')})}>Edit & view timeline</button><button onClick={()=>run(async()=>{if(confirm('Move this record to the recycle bin?')){await api('/applications/'+r.id,'DELETE');await load()}})}>Delete</button></nav>}</section>)}
 <nav>{offset>0&&<button onClick={()=>run(()=>load(query,trash,offset-20))}>Previous</button>}{rows.length===20&&<button onClick={()=>run(()=>load(query,trash,offset+20))}>Next</button>}</nav></>}
 {mode==='edit'&&<form onSubmit={submit}><h1>Application</h1>
 <Field name="companyName" label="Company" value={record.companyName}/><Field name="jobTitle" label="Job title" value={record.jobTitle}/><label>Status<select name="status" defaultValue={record.status||'Applied'}>{statuses.map(s=><option key={s}>{s}</option>)}</select></label>
 <Field name="submittedOn" label="Submission date (optional for Saved)" type="date" value={record.submittedOn} required={false}/>
 {['location','reference','notes'].map(k=><Field key={k} name={k} label={k} value={record[k]} required={false}/>)}
 <button>Save</button><button type="button" onClick={()=>set('workspace')}>Cancel</button>
 {events.map(e=><p key={e.revision}>{e.event} · {e.status} · {new Date(e.changed_at).toLocaleString()}</p>)}</form>}
 </main>
}
createRoot(document.getElementById('root')).render(<Workspace/>)
