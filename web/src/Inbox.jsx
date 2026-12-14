import React,{lazy,Suspense,useState} from 'react'
import {Bell,SlidersHorizontal,ShieldCheck} from 'lucide-react'
import './operations.css'

const Admin=lazy(()=>import('./Admin'))
function Settings({initial,zone,mailbox,api,reload}){
 const [prefs,set]=useState(initial),[busy,wait]=useState(false),[error,warn]=useState(''),[note,say]=useState('')
 function edit(key,value){
  set({...prefs,[key]:value,...(key==='enabled'&&!value?{email:false}:{})});say('');warn('')
 }
 function toggle(key,title){
  return <label className="opt"><input type="checkbox" checked={prefs[key]} disabled={key!=='enabled'&&!prefs.enabled}
   onChange={e=>edit(key,e.target.checked)}/>{title}</label>
 }
 function number(key,label,min,max){
  return <label>{label}<input name={key} type="number" required min={min} max={max} value={prefs[key]}
   onChange={e=>edit(key,e.target.value===''?'':Number(e.target.value))}/></label>
 }
 async function save(e){
  e.preventDefault()
  if(prefs.early<=prefs.late){warn('The first reminder must come before the second.');return}
  wait(true);warn('');say('')
  try{await api('/notifications/preferences','PUT',prefs);say('Preferences saved.');reload()}
  catch(e){warn(e.message)}finally{wait(false)}
 }
 return <section><h2><SlidersHorizontal/>Reminder preferences</h2>
  <p>Times follow {zone}. Set interview alerts separately when scheduling each round.</p>
  <form onSubmit={save}>
   {toggle('enabled','Application reminders, offers and announcements')}
   {toggle('daily','Daily task summary')}{toggle('weekly','Sunday performance report')}
   <div className="op-fields">
    {number('hour','Local hour (0–23)',0,23)}
    {number('follow','Follow up after (days)',1,90)}
    {number('early','First alert (days before)',1,30)}
    {number('late','Second alert (days before)',0,29)}
   </div>
   <small>Alerts apply to application and offer deadlines. A specific follow-up date overrides the default.</small>
   {mailbox&&toggle('email','Save reminder previews in the local development mailbox')}
   <small>External email delivery is disabled. No messages go to employers.</small>
   {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
   <button disabled={busy}>Save preferences</button>
  </form>
 </section>
}
export function Inbox({api,me,inbox,offset,pageInbox,reload,refresh}){
 const [admin,manage]=useState(false),[error,warn]=useState('')
 async function read(id){
  warn('')
  try{await api('/notifications/'+id+'/read','POST');reload()}catch(e){warn(e.message)}
 }
 return <div className="operations">
  {inbox.admin&&<button className="secondary" onClick={()=>manage(!admin)}><ShieldCheck/>{admin?'Back to notifications':'Administration'}</button>}
  {admin&&inbox.admin?<Suspense fallback={<p role="status">Opening administration…</p>}><Admin api={api} refresh={refresh}/></Suspense>:
   <div className="op-grid">
    <section><div className="spread"><h2><Bell/>Inbox</h2><strong>{inbox.unread} unread</strong></div>
     {error&&<p role="alert">{error}</p>}
     {!inbox.items.length&&<p>You’re all caught up. New reminders and announcements will appear here.</p>}
     {inbox.items.map(row=><article key={row.id} className={row.read_at?'':'unread'}>
      <p>{row.body}</p><div className="spread"><small>{new Date(row.created_at).toLocaleString(undefined,{timeZone:me.timezone})}
       {row.mail_state!=='off'&&' · Local mailbox: '+row.mail_state}</small>
       {!row.read_at&&<button className="secondary" onClick={()=>read(row.id)}>Mark read</button>}</div>
     </article>)}
     <div className="op-actions">
      {offset>0&&<button className="secondary" onClick={()=>pageInbox(offset-20)}>Newer</button>}
      {inbox.more&&<button className="secondary" onClick={()=>pageInbox(offset+20)}>Older</button>}
     </div>
    </section>
    <Settings initial={inbox.preferences} api={api} mailbox={inbox.mailbox} zone={me.timezone} reload={reload}/>
   </div>}
 </div>
}
