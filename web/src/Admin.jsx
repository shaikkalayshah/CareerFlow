import React,{useEffect,useState} from 'react'

const tabs={overview:'Overview',users:'Users',jobs:'Listings',reports:'Reported jobs',questions:'Interview questions',aptitude:'Aptitude',announcements:'Announcements',logs:'System log'}
const ceilings={texts:20,voices:3,emails:10,resumes:20,bookmarks:500}
const captions={texts:'Text requests / day',voices:'Voice sessions / day',emails:'Mail previews / day',resumes:'Resume uploads',bookmarks:'Saved jobs'}

function Overview({data,send,busy}){
 const cards=[['Accounts',data.accounts],['Suspended',data.suspended],['Open reports',data.reports],['Failed previews',data.mailFailures],
 ['API requests',data.api.requests],['Server errors',data.api.errors],['Mean time',data.api.meanMs+' ms'],['Feed requests',data.api.feedRequests]]
 return <>
  <div className="op-cards">{cards.map(([key,value])=><section key={key}><small>{key}</small><strong>{value}</strong></section>)}</div>
  <div className="op-grid">
   <section><h2>Service health</h2><p>Database · {data.database}</p><p>Job feed · {data.feed}</p>
    <small>API and feed counters cover the current server process. Check the system log for recent failures.</small>
    <h3>Assistant usage</h3>
    {['text','voice'].map(kind=><p key={kind}>{kind==='text'?'Text requests':'Voice sessions'} · {data.assistant.find(r=>r.kind===kind)?.requests||0}</p>)}
    <small>Totals cover retained usage keys for the last 91 days. External AI is disabled.</small>
   </section>
   <section><h2>Per-account limits</h2><p>Changes affect all users. Environment limits still apply. Existing records are kept.</p>
    <form key={JSON.stringify(data.limits)} onSubmit={e=>{
     e.preventDefault()
     send('limits',Object.fromEntries([...new FormData(e.currentTarget)].map(([k,v])=>[k,Number(v)])),'Update limits for all accounts?')
    }}>
     <div className="op-fields">{Object.entries(ceilings).map(([key,max])=><label key={key}>{captions[key]}
      <input name={key} type="number" min="0" max={max} defaultValue={data.limits[key]} required/></label>)}</div>
     <button disabled={busy}>Update limits</button>
    </form>
   </section>
  </div>
 </>
}
function Create({tab,send,busy}){
 const action={questions:'question',aptitude:'test',announcements:'announce'}[tab]
 if(!action)return null
 async function submit(e){
  e.preventDefault()
  const form=e.currentTarget,body=Object.fromEntries(new FormData(form))
  if(action==='test'){
   body.choices=['A','B','C','D'].map(k=>{const text=body[k];delete body[k];return text})
   body.solution=Number(body.solution)
  }
  if(await send(action,body,action==='announce'?'Publish this announcement to users?':'Publish to the practice bank?'))form.reset()
 }
 return <section><details><summary>{action==='announce'?'New announcement':action==='test'?'New one-question test':'New interview question'}</summary>
  <form onSubmit={submit}>
   {action==='announce'?<label>Announcement<textarea name="body" required maxLength={800}/></label>:<>
    {action==='question'?<div className="op-fields">
     <label>Category<select name="category"><option>Technical</option><option>HR</option></select></label>
     <label>Topic<input required name="topic" maxLength={64}/></label>
     <label>Difficulty<input name="difficulty" required maxLength={24}/></label>
    </div>:<label>Test title<input name="title" required maxLength={100}/></label>}
    <label>Question<textarea name="prompt" required maxLength={3000}/></label>
    {action==='test'?<>
     <div className="op-fields">{['A','B','C','D'].map(k=><label key={k}>Choice {k}<input name={k} required maxLength={240}/></label>)}</div>
     <label>Correct choice<select name="solution">{['A','B','C','D'].map((k,i)=><option key={k} value={i}>{k}</option>)}</select></label>
     <label>Explanation<textarea name="explanation" required maxLength={3000}/></label>
    </>:<label>Answer guidance<textarea name="guidance" required maxLength={5000}/></label>}
   </>}
   <button disabled={busy}>Publish</button>
  </form>
 </details></section>
}
function Row({tab,row,send,busy}){
 const button=(action,label,message)=><button disabled={busy} className="secondary" onClick={()=>send(action,{id:String(row.id)},message||label+'?')}>{label}</button>
 const listing=tab==='jobs'||tab==='reports',practice=tab==='questions'||tab==='aptitude'
 return <article>
  {tab==='users'&&<><strong>{row.email}</strong><p>{row.state} {row.protected_account&&'· Administrator'}</p>
   {!row.protected_account&&['ACTIVE','SUSPENDED'].includes(row.state)&&(row.state==='ACTIVE'?button('suspend','Suspend','Suspend this account and revoke all sessions?'):button('activate','Activate'))}</>}
  {listing&&<><strong>{row.company} · {row.title}</strong>
   <p>{row.source||row.category} · {row.hidden?'Hidden':'Visible'} {row.reports&&'· '+row.reports+' '+row.state}</p>
   <div className="op-actions">{row.hidden?button('restore','Restore listing'):button('hide','Hide listing')}
    {row.state==='Open'&&button('resolve','Resolve all reports','Resolve all open reports for this listing?')}</div></>}
  {practice&&<><small>{row.title||[row.category,row.topic,row.difficulty].join(' · ')} · {row.archived?'Archived':'Active'}</small>
   <p>{row.prompt}</p><details><summary>Review answer</summary>
    {row.guidance||<>{[row.choice_a,row.choice_b,row.choice_c,row.choice_d].map((c,i)=><p key={i}>{i===row.solution?'Correct · ':''}{c}</p>)}{row.explanation}</>}
   </details>
   {button((row.archived?'open':'archive')+(tab==='questions'?'Question':'Test'),row.archived?'Restore':'Archive',tab==='questions'?'Change question availability?':'Change availability for the entire test?')}</>}
  {tab==='announcements'&&<><p>{row.body}</p>{row.active?button('withdraw','Withdraw'):<small>Withdrawn</small>}</>}
  {tab==='logs'&&<><strong>{row.action_code}</strong><p>{row.target}</p></>}
  {row.created_at&&<small>{new Date(row.created_at).toLocaleString()}</small>}
 </article>
}
export default function Admin({api,refresh}){
 const [tab,pick]=useState('overview'),[offset,page]=useState(0),[data,show]=useState(null)
 const [version,reload]=useState(0),[busy,wait]=useState(false),[error,warn]=useState(''),[note,say]=useState('')
 useEffect(()=>{
  let active=true
  api('/admin/'+tab+'?offset='+offset).then(d=>{if(active)show(d)}).catch(e=>{if(active){show(null);warn(e.message)}})
  return ()=>{active=false}
 },[tab,offset,version,refresh])
 function go(section,n=0){show(null);pick(section);page(n);warn('');say('');reload(v=>v+1)}
 async function send(action,body,message){
  if(!confirm(message))return false
  wait(true);warn('');say('')
  try{
   await api('/admin/'+action,'POST',body);reload(v=>v+1);say('Changes saved.');return true
  }catch(e){warn(e.status===409?'Record changed. Refresh and try again.':e.message);return false}
  finally{wait(false)}
 }
 return <div>
  <h2>Administration</h2>
  <nav aria-label="Administration" className="op-actions">{Object.entries(tabs).map(([key,label])=>
   <button className="secondary" key={key} aria-current={tab===key?'page':undefined} disabled={busy} onClick={()=>go(key)}>{label}</button>)}</nav>
  {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
  {!data&&!error&&<p role="status">Loading…</p>}
  {data&&(tab==='overview'?<Overview {...{data,send,busy}}/>:<>
   <Create {...{tab,send,busy}}/>
   <section>{!data.items.length&&<p>No records here.</p>}
    {data.items.map((row,i)=><Row key={i} {...{row,tab,send,busy}}/>)}
    <div className="op-actions">
     {offset>0&&<button className="secondary" onClick={()=>go(tab,offset-20)}>Previous</button>}
     {data.more&&<button className="secondary" onClick={()=>go(tab,offset+20)}>Next</button>}
    </div>
   </section>
  </>)}
 </div>
}
