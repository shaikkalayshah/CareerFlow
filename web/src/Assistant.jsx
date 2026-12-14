import React,{useState,useEffect,useRef} from 'react'
import {Sparkles,History,ArrowRight} from 'lucide-react'
import {Dialog} from './ApplicationEditor'
import {ChooseApplication} from './RoundEditor'
import Recorder,{checkMic} from './Recorder'
import './assistant.css'

const tasks={ask:'Ask a career question',roadmap:'Four-week roadmap',gap:'Skill gaps & resources',search:'Job search strategy',
 insight:'Weekly progress insight',cover:'Cover letter',recruiter:'Recruiter message',followup:'Follow-up email',
 resume:'Resume review',summary:'Professional summary',bullet:'Resume bullet',questions:'Interview questions',
 mock:'Text mock interview',voice:'Voice mock interview'}

function Result({turn,submit,busy,remaining,back}){
 const [answer,type]=useState(''),[note,say]=useState('')
 const questions=turn.questions?.split('\n'),answered=turn.answers||[],index=answered.length
 async function copy(){
  try{await navigator.clipboard.writeText(turn.reply);say('Copied')}
  catch{say('Select the text to copy it manually.')}
 }
 return <section>
  <div className="spread"><h2>{tasks[turn.task]}</h2><button className="secondary" disabled={busy} onClick={back}>New request</button></div>
  <small>{turn.contextLabel} · Expires {new Date(turn.expiresAt).toLocaleDateString()}</small>
  {turn.prompt&&<p className="request">{turn.prompt}</p>}
  <p className="reply">{turn.reply}</p>
  {!questions?<><button className="secondary" onClick={copy}>Copy response</button><small role="status">{note}</small></>:
   <>
    {answered.map((a,i)=><article key={a.id}><strong>{questions[i]}</strong><p className="request">{a.prompt}</p><p className="reply">{a.reply}</p></article>)}
    {index<questions.length?<form onSubmit={async e=>{
     e.preventDefault()
     if(await submit({task:'answer',position:index+1,parentId:turn.id,prompt:answer}))type('')
    }}>
     <h3>Question {index+1} of 3</h3><strong>{questions[index]}</strong>
     {turn.task==='voice'&&<Recorder key={index}/>}
     <label>Written answer<textarea name="mockAnswer" value={answer} onChange={e=>type(e.target.value)} required maxLength={5000} rows={5}/></label>
     <button disabled={busy||!answer.trim()||!remaining}>Check my answer</button>
    </form>:<h3>Practice complete · Review your feedback above</h3>}
   </>}
 </section>
}

export default function Assistant({api,refresh}){
 const [data,show]=useState(null),[offset,page]=useState(0),[version,reload]=useState(0)
 const [turn,open]=useState(null),[task,pick]=useState('ask'),[prompt,type]=useState('')
 const [profile,useSkills]=useState(false),[metrics,useProgress]=useState(false),[app,select]=useState(null)
 const [resumes,list]=useState(null),[resumeId,choose]=useState(''),[consent,allow]=useState(false)
 const [dialog,toggle]=useState(false),[busy,set]=useState(false),[error,warn]=useState('')
 const attempt=useRef(null),alive=useRef(true)
 const context=profile||metrics||app||resumeId,voice=task==='voice'
 useEffect(()=>{alive.current=true;return ()=>{alive.current=false}},[])
 useEffect(()=>{
  let active=true
  api('/assistant?offset='+offset).then(d=>{if(active)show(d)}).catch(e=>{if(active)warn(e.message)})
  return ()=>{active=false}
 },[version,refresh,offset])
 function reset(){
  select(null);choose('');useSkills(false);useProgress(false);allow(false);type('');list(null)
 }
 async function run(action){
  set(true);warn('')
  try{await action();return true}
  catch(e){warn(({429:'Daily quota reached. Try again after local midnight.',409:'Already processed. Reopen the latest entry from history.'})[e.status]||e.message);return false}
  finally{set(false)}
 }
 function submit(body){
  return run(async()=>{
   const serialized=JSON.stringify(body)
   if(attempt.current?.serialized!==serialized)attempt.current={serialized,key:crypto.randomUUID()}
   if(body.task==='voice'){
    await checkMic()
    if(!alive.current)return
   }
   const result=await api('/assistant','POST',body,null,{'Idempotency-Key':attempt.current.key})
   open(body.parentId?await api('/assistant/'+body.parentId):result)
   attempt.current=null;reset();page(0);reload(n=>n+1)
  })
 }
 function clear(){
  if(confirm('Delete all career assistant history and written mock answers? Daily usage stays unchanged.'))
   run(async()=>{await api('/assistant','DELETE');reset();open(null);show(null);page(0);reload(n=>n+1);attempt.current=null})
 }
 return <div className="coach">
  <section className="coach-banner">
   <h2><Sparkles/>Local coaching · External AI off</h2>
   <p>CareerFlow uses rules and templates on its server. Check drafts and replace placeholders before copying. Nothing is sent to employers.</p>
   {data&&<strong>{data.textLeft} text requests · {data.voiceLeft} voice sessions left today</strong>}
  </section>
  {error&&<p role="alert">{error}</p>}
  {!data&&!error&&<p role="status">Loading your history…</p>}
  {data&&<div className="coach-grid">
   {turn?<Result key={turn.id} turn={turn} submit={submit} busy={busy} remaining={data.textLeft} back={()=>{open(null);warn('')}}/>:
    <section><form onSubmit={e=>{
     e.preventDefault()
     submit({task,prompt,useProfile:profile,useMetrics:metrics,applicationId:app?.id||null,resumeId:resumeId||null,consent})
    }}>
     <label>Coaching task<select value={task} onChange={e=>{pick(e.target.value);allow(false);warn('')}}>
      {Object.entries(tasks).map(([key,label])=><option key={key} value={key}>{label}</option>)}
     </select></label>
     <label>Question or context<textarea name="coachPrompt" value={prompt} required={task==='ask'} rows={4} maxLength={5000}
      placeholder="Try “Plan a Java learning roadmap” or paste a job description." onChange={e=>type(e.target.value)}/></label>
     <fieldset onChange={()=>allow(false)}>
      <legend>Optional private context</legend>
      <label><input type="checkbox" checked={profile} onChange={e=>useSkills(e.target.checked)}/>Use profile role and skills</label>
      <label><input type="checkbox" checked={metrics} onChange={e=>useProgress(e.target.checked)}/>Use application metrics for progress insights</label>
      <div className="coach-tools">
       <button type="button" className="secondary" onClick={()=>{allow(false);app?select(null):toggle(true)}}>{app?'Remove '+app.companyName+' · '+app.jobTitle:'Choose application'}</button>
       {resumes===null?<button type="button" className="secondary" disabled={busy} onClick={()=>run(async()=>list((await api('/resumes')).items))}>Choose resume</button>:
        resumes.length?<label>Resume version<select value={resumeId} onChange={e=>choose(e.target.value)}><option value="">None</option>{resumes.map(r=><option key={r.id} value={r.id}>{r.label}</option>)}</select></label>:<small>No uploaded resumes</small>}
      </div>
     </fieldset>
     {!!context&&<label><input type="checkbox" required checked={consent} onChange={e=>allow(e.target.checked)}/>Allow CareerFlow to use these records for this request</label>}
     {voice&&<small>Allow microphone access to start. Recordings are for local playback only. Each written answer uses one text request.</small>}
     {task==='mock'&&<small>Starting and checking each answer use one text request each.</small>}
     <button disabled={busy||!!context&&!consent||!(voice?data.voiceLeft:data.textLeft)}>{voice?'Allow microphone and start':task==='mock'?'Start text interview':'Get guidance'}<ArrowRight/></button>
    </form></section>}
   <section>
    <h2><History/>Recent requests</h2>
    <small>Saved for up to 90 days. Clear history anytime without resetting daily limits.</small>
    {!data.items.length&&<p>No saved requests yet.</p>}
    {data.items.map(row=><button key={row.id} className="feed" disabled={busy} onClick={()=>run(async()=>{open(await api('/assistant/'+row.id));reset()})}>
     {tasks[row.task]}<small>{row.prompt.slice(0,60)||row.contextLabel}</small>
    </button>)}
    <div className="coach-tools">
     {offset>0&&<button className="secondary" disabled={busy} onClick={()=>page(offset-20)}>Newer</button>}
     {data.more&&<button className="secondary" disabled={busy} onClick={()=>page(offset+20)}>Older</button>}
     {!!data.items.length&&<button className="text-link" disabled={busy} onClick={clear}>Clear history</button>}
    </div>
   </section>
  </div>}
  {busy&&<small role="status">Working…</small>}
  {dialog&&<Dialog title="Application context" close={()=>toggle(false)}><ChooseApplication api={api} choose={row=>{select(row);allow(false);toggle(false)}}/></Dialog>}
 </div>
}
