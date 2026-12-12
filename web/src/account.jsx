import React,{useState,useEffect} from 'react'
import {createRoot} from 'react-dom/client'
import '@fontsource-variable/inter'
import './account.css'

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
 if(!response.ok)throw new Error(({400:'Check the required fields and dates.',401:'Sign in with your email and password.',403:'Session expired. Reload the page.',404:'This record is unavailable.',409:'A matching record already exists.',412:'A newer version is available. Reload before editing.'})[response.status]||'Request failed. Try again.')
 const text=await response.text()
 return text?JSON.parse(text):null
}
function Field({name,label,value,type='text',required=true,...props}){
 return <label>{label}<input name={name} defaultValue={value??''} type={type} required={required} {...props}/></label>
}
function Workspace(){
 const [me,user]=useState(null),[mode,set]=useState('loading'),[error,warn]=useState(''),[rows,list]=useState([]),[record,edit]=useState({}),[trash,bin]=useState(false),[events,history]=useState([]),[query,search]=useState(''),[offset,page]=useState(0)
 const run=async action=>{warn('');try{await action()}catch(e){warn(e.message)}}
 async function load(q='',deleted=false,n=0){
  const data=await api('/applications?limit=20&offset='+n+'&trash='+deleted+'&q='+encodeURIComponent(q))
  list(data);bin(deleted);page(n);search(q);set('workspace')
 }
 async function resume(){
  const profile=await api('/me');user(profile)
  if(profile.onboarded)await load()
  else set('profile')
 }
 useEffect(()=>{resume().catch(()=>set('login'))},[])
 function submit(event){
  event.preventDefault()
  const data=Object.fromEntries(new FormData(event.currentTarget))
  run(async()=>{
   if(mode==='register'){await api('/auth/register','POST',data);set('login');return}
   if(mode==='login'){await api('/auth/login','POST',data);await resume();return}
   if(mode==='profile'){await api('/me','PUT',{...data,weeklyGoal:Number(data.weeklyGoal)});await resume();return}
   if(mode==='edit'){
    data.submittedOn=data.submittedOn||null
    await api('/applications'+(record.id?'/'+record.id:''),record.id?'PUT':'POST',data,record.revision)
    await load()
   }
  })
 }
 return <main><header><b>CareerFlow</b>{me&&<button onClick={()=>run(async()=>{await api('/auth/logout','POST');location.reload()})}>Sign out</button>}</header>
 <p>Development workspace · Use test data only</p>
 {error&&<p role="alert">{error}</p>}
 {mode==='loading'&&<p>Loading…</p>}
 {['login','register'].includes(mode)&&<form key={mode} onSubmit={submit}><h1>{mode==='login'?'Sign in':'Create an account'}</h1>
 {mode==='register'&&<Field name="name" label="Name"/>}
 <Field name="email" type="email" label="Email"/><Field name="password" type="password" label="Password (12–72 characters)" minLength={12} maxLength={72}/>
 <button>Continue</button><button type="button" onClick={()=>{warn('');set(mode==='login'?'register':'login')}}>{mode==='login'?'Register':'Back to sign in'}</button></form>}
 {mode==='profile'&&<form onSubmit={submit}><h1>Set up your profile</h1>
 <Field name="name" label="Name" value={me.name}/><Field name="skills" label="Skills" value={me.skills}/><Field name="preferredRole" label="Preferred role" value={me.preferredRole}/>
 <Field name="weeklyGoal" label="Weekly application goal" value={me.weeklyGoal} type="number" min={1}/><Field name="timezone" label="Time zone" value={me.timezone}/><Field name="currency" label="Currency" value={me.currency} pattern="INR|USD|EUR|GBP"/><button>Save profile</button></form>}
 {mode==='workspace'&&<><h1>{trash?'Recycle bin':'Welcome, '+me.name}</h1><p>{me.preferredRole} · Weekly target {me.weeklyGoal}</p>
 <nav><button onClick={()=>{edit({});history([]);set('edit')}}>Add application</button><button onClick={()=>set('profile')}>Profile</button><button onClick={()=>run(()=>load('',!trash))}>{trash?'Applications':'Recycle bin'}</button></nav>
 <form onSubmit={e=>{e.preventDefault();run(()=>load(e.target.query.value,trash))}}><Field name="query" label="Company or role" required={false} value={query}/><button>Search</button></form>
 {!rows.length&&<p>No results on this page.</p>}
 {rows.map(r=><section key={r.id}><h2>{r.jobTitle} · {r.companyName}</h2><p>{r.status} · {r.submittedOn||'Unsubmitted'}</p>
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
