import React,{useState,useEffect} from 'react'
import {createRoot} from 'react-dom/client'
import '@fontsource-variable/inter'
import './account.css'
import Profile from './Profile'
import Privacy,{Alerts,Tour} from './Privacy'
import Security,{CodeField,Providers} from './Security'

const Pipeline=React.lazy(()=>import('./Pipeline'))
async function api(route,method='GET',payload,revision,extra){
 const headers={...extra}
 const multipart=payload instanceof FormData
 if(method!=='GET'){
  const csrf=await api('/csrf')
  headers[csrf.headerName]=csrf.token
 }
 const login=route==='/auth/login'
 if(payload&&!multipart)headers['Content-Type']=login?'application/x-www-form-urlencoded':'application/json'
 if(revision)headers['If-Match']=String(revision)
 const response=await fetch('/api/v1'+route,{method,headers,body:multipart?payload:login?new URLSearchParams(payload):JSON.stringify(payload),cache:'no-store'})
 if(login&&response.status===202)return {challenge:true}
 if(!response.ok){
  if(response.status===401&&/^\/(applications|interviews|jobs|prep|offers|salary|assistant|notifications|admin|analytics|dashboard|trash|resumes|resume-versions)/.test(route))location.reload()
  const code=response.status===409?(await response.json().catch(()=>null))?.code:null
  const error=new Error(code==='DUPLICATE_REFERENCE'?'This company and reference ID already exist. Check the recycle bin too.': ({400:['/auth/reset','/auth/verify'].includes(route)?'Check your code and any new password. Request a fresh code if yours has expired.':'Check the required fields and dates.',429:'Too many attempts. Wait one minute before trying again.',503:'This service is unavailable. Check the server configuration.',401:route==='/sessions/challenge'?'Code invalid, expired or already used. Try a fresh code or sign in again.':'Check your password and any required code.',403:'Session expired. Reload the page.',404:'This record is unavailable.',409:'A matching record already exists.',412:'A newer version is available. Reload before editing.'})[response.status]||'Request failed. Try again.')
  error.code=code;error.status=response.status
  throw error
 }
 const text=await response.text()
 const result=text?JSON.parse(text):null
 if(Array.isArray(result)&&response.headers.has('X-Total-Count'))result.total=Number(response.headers.get('X-Total-Count'))
 return result
}
function Field({name,label,value,type='text',required=true,...props}){
 return <label>{label}<input name={name} defaultValue={value??''} type={type} required={required} {...props}/></label>
}
function MailActions({change,status}){
 if(status==='loading')return <p role="status">Checking registration availability…</p>
 if(status==='local'||status==='email')return <>
  <button type="button" onClick={()=>change('register')}>Register</button>
  <button type="button" onClick={()=>change('forgot')}>Forgot password?</button>
  <button type="button" onClick={()=>change('verify')}>Verify email</button>
 </>
 return <div>
  <p role="status">{status==='closed'
   ?'Only existing test accounts can sign in. Registration and password resets are disabled because this workspace cannot send email.'
   :'Could not check registration availability. Reload the page to try again.'}</p>
  <a href="https://careerflow-pilot-in.coiledcondor4.chatgpt.site/" referrerPolicy="no-referrer">Try the demo with fictional data</a>
 </div>
}
export function Workspace(){
 const [alerts,notify]=useState([]),[tour,showTour]=useState(false)
 const [providers,setProviders]=useState([])
 const [delivery,setDelivery]=useState('loading')
 const [provider,setProvider]=useState('Brevo')
 const remote=delivery==='email'
 const [busy,setBusy]=useState(false)
 const [sessions,devices]=useState([]),[notice,message]=useState('')
 const change=(next,text='')=>{set(next);warn('');message(text)}
 const [me,user]=useState(null),[mode,set]=useState('loading'),[error,warn]=useState(''),[counter,bump]=useState(0)
 const run=async action=>{warn('');try{await action()}catch(e){warn(e.message)}}
 function load(){set('workspace');bump(n=>n+1)}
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
  api('/auth/register').then(options=>{setProvider(options?.gmail?'Google (Gmail)':'Brevo');setDelivery(options?.email===true?'email':options?.localMailbox===true?'local':'closed')})
   .catch(()=>setDelivery('error'))
  api('/auth/providers').then(setProviders).catch(()=>setProviders([]))
  const hash=location.hash
  if(hash)window.history.replaceState(null,'',location.pathname)
  if(hash==='#challenge'){change('challenge');return}
  if(hash==='#deleted')message('Your CareerFlow account has been deleted.')
  if(hash==='#linked')message('Provider connected. Sign in to continue.')
  if(hash==='#provider-error')warn('Provider sign-in failed. If you already registered, sign in with your password and connect Google in Security. For other email providers, register by email first.')
  resume().catch(()=>set('login'))
 },[])
 function submit(event){
  event.preventDefault()
  if(busy)return
  setBusy(true)
  const data=Object.fromEntries(new FormData(event.currentTarget))
  if(data.email)data.email=data.email.trim().toLowerCase()
  run(async()=>{
   if(['register','forgot','resend','verify','reset'].includes(mode)){
    if(data.token)data.token=data.token.trim()
    try{await api('/auth/'+mode,'POST',data)}
    catch(e){
     if(mode==='register' && e.status===409)throw Error('This address is already registered. Sign in, reset your password or select Verify email to request a fresh code.')
     throw e
    }
    if(mode==='verify'||mode==='reset')change('login',mode==='verify'?'Email verified. Sign in to continue.':'Password updated. Sign in again on each device.')
    else change(mode==='forgot'?'reset':'verify',remote?'If eligible, check your inbox and spam folder. Wait one minute before requesting another code.':'If eligible, your code is in the local test mailbox. Wait one minute between requests.')
    return
   }
   if(mode==='login'){
    message('')
    const result=await api('/auth/login','POST',data)
    if(result?.challenge){change('challenge');return}
    await resume();return
   }
   if(mode==='challenge'){await api('/sessions/challenge','POST',data);await resume();return}
  }).finally(()=>setBusy(false))
 }
 return <main className={mode==='workspace'?'workspace':''}><header><b>CareerFlow</b>{me?.photo&&<img className="avatar" src={me.photo} alt="Your profile"/>}{me&&<button onClick={()=>run(async()=>{await api('/auth/logout','POST');location.reload()})}>Sign out</button>}</header>
 <p>Staging · Use test data only · <a href="/offline.html">Offline practice</a></p>
 {notice&&<p role="status">{notice}</p>}
 {error&&<p role="alert">{error}</p>}
 {(mode==='login'||mode==='register')&&<Providers providers={providers} signup={remote}/>}
 {mode==='challenge'&&<form key="challenge" onSubmit={submit}><h1>Verify sign-in</h1><p>Enter a fresh code within five minutes. If you just enabled two-factor authentication, wait for the next code.</p><CodeField/><button disabled={busy}>Verify</button><button type="button" onClick={()=>change('login')}>Return to sign in</button></form>}
 {mode==='security'&&<Security api={api} providers={providers} back={()=>change('workspace')}/>}
 {mode==='loading'&&<p>Loading…</p>}
 {['login','register','verify','resend','forgot','reset'].includes(mode)&&<form key={mode} onSubmit={submit}>
 <h1>{{login:'Sign in',register:'Create an account',verify:'Verify your email',resend:'Request a verification code',forgot:'Forgot your password?',reset:'Choose a new password'}[mode]}</h1>
 {mode==='register'&&<Field name="name" label="Name" autoComplete="name"/>}
 {['register','resend','forgot'].includes(mode)&&(remote?<p>By submitting, you request a one-time code by email. {provider} processes your email address and code to deliver it.</p>:<p>Development only. The server writes codes to its local test mailbox. No email will be sent.</p>)}
 {['login','register','resend','forgot'].includes(mode)&&<Field name="email" type="email" label="Email" autoComplete="email"/>}
 {['reset','verify'].includes(mode)&&<><p>Paste the code from {remote?'your latest CareerFlow email':'the latest test message'}. It expires in {mode==='reset'?'15 minutes':'24 hours'}.</p><Field name="token" label="One-time code" autoCapitalize="none" autoComplete="one-time-code" spellCheck="false"/></>}
 {['login','register','reset'].includes(mode)&&<Field name="password" type="password" label={mode==='login'?'Password':'Password (12–72 characters, up to 72 bytes)'} autoComplete={mode==='login'?'current-password':'new-password'} minLength={12} maxLength={72}/>}
 {mode==='login'&&<label className="check"><input type="checkbox" name="remember" value="true"/>Remember me on this device for up to 7 days</label>}
 <button disabled={busy} aria-busy={busy}>{busy?'Please wait…':{login:'Sign in',register:'Create account',verify:'Verify code',resend:'Request code',forgot:'Request reset code',reset:'Reset password'}[mode]}</button>
 <nav>{mode==='login'?<MailActions change={change} status={delivery}/>:<button type="button" onClick={()=>change('login')}>Back to sign in</button>}
 {mode==='verify'&&<button type="button" onClick={()=>change('resend')}>Resend code</button>}
 {mode==='reset'&&<button type="button" onClick={()=>change('forgot')}>Request another code</button>}
 {mode==='forgot'&&<button type="button" onClick={()=>change('reset')}>I have a code</button>}</nav></form>}
 {mode==='sessions'&&<><h1>Active sessions</h1><button onClick={()=>change('workspace')}>Back to dashboard</button>
 {sessions.map(s=><section key={s.id}><h2>{s.currentSession?'This session':'Other session'}</h2><p>{s.remembered?'Remembered browser · ':''}Started {new Date(s.startedAt).toLocaleString(undefined,{timeZone:me.timezone})}</p><p>Expires {new Date(s.expiresAt).toLocaleString(undefined,{timeZone:me.timezone})}</p>
 {!s.currentSession&&<button onClick={()=>run(async()=>{if(!confirm('Sign out this session?'))return;await api('/sessions/'+s.id,'DELETE');devices(await api('/sessions'))})}>Sign out this session</button>}</section>)}</>}
 {mode==='profile'&&<Profile me={me} save={saveProfile} back={()=>change('workspace')}/>}
 {mode==='privacy'&&<Privacy api={api} back={()=>change('workspace')}/>}
 {mode==='workspace'&&<React.Suspense fallback={<p role="status" className="loading-workspace">Loading workspace…</p>}><Pipeline api={api} me={me} navigate={change} review={review} refresh={counter}>
 <Alerts alerts={alerts} timezone={me.timezone} review={review} dismiss={id=>run(async()=>{await api('/me/alerts/'+id+'/read','POST');notify(await api('/me/alerts'))})}/>
 {tour&&<Tour finish={()=>showTour(false)}/>}
 <details><summary>Workspace guide and sample data</summary><p>Sample records are fictional. Removing them also deletes any edits you made to those examples.</p>
 <nav><button onClick={()=>showTour(true)}>Start tour</button><button onClick={()=>run(()=>samples(false))}>Add samples</button><button className="secondary" onClick={()=>run(()=>samples(true))}>Remove samples</button></nav></details>
 </Pipeline></React.Suspense>}
 </main>
}
const root=document.getElementById('root')
if(root)createRoot(root).render(<Workspace/>)

if('serviceWorker' in navigator)navigator.serviceWorker.register('/sw.js').catch(()=>console.warn('Offline practice unavailable'))
