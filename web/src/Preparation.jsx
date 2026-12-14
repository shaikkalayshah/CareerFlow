import React,{useEffect,useState} from 'react'
import {BookOpen,ChartColumn,ChevronRight,ClipboardCheck,GraduationCap,Search} from 'lucide-react'
import {PracticeCard,Aptitude,Result} from './PracticeDialogs'
import './preparation.css'

const filters={role:'',topic:'',state:'',q:''}
function useSummary(api,refresh){
 const [summary,set]=useState(null),[error,warn]=useState('')
 useEffect(()=>{
  let live=true
  api('/prep/summary').then(data=>{if(live){set(data);warn('')}}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[refresh])
 return {summary,error}
}
function percent(score){return score==null?'—':score+'%'}
export function PrepWidget({api,refresh,visit}){
 const {summary:s,error}=useSummary(api,refresh)
 return <section className="study-widget">
  <div className="spread"><h2><GraduationCap/>Interview preparation</h2><button className="text-link" onClick={visit}>Open practice<ChevronRight/></button></div>
  {error?<p role="alert">{error}</p>:s?<><p>{s.practiced} of {s.total} prompts practiced · {s.ready} marked ready · {percent(s.score)} aptitude score</p>
   <progress aria-label="Prompts practiced" value={s.practiced} max={s.total||1}/></>:<small>Loading preparation…</small>}
 </section>
}
function Progress({summary:s,open}){
 return <div className="prep-stats">
  <button onClick={()=>open('All prompts','Practiced')}><BookOpen/><span>Practiced<strong>{s.practiced} / {s.total}</strong></span></button>
  <button onClick={()=>open('Technical','Review')}><ClipboardCheck/><span>Practice again<strong>{s.practiced-s.ready}</strong></span></button>
  <button onClick={()=>open('Aptitude')}><ChartColumn/><span>Aptitude score<strong>{percent(s.score)}</strong></span></button>
 </div>
}
function Pager({total,offset,page}){
 if(total<=10)return null
 return <nav className="pager"><button disabled={!offset} onClick={()=>page(offset-10)}>Previous</button>
  Page {offset/10+1} of {Math.ceil(total/10)}
  <button disabled={offset+10>=total} onClick={()=>page(offset+10)}>Next</button></nav>
}
export default function Preparation({api,me,refresh,reload}){
 const {summary:s,error:problem}=useSummary(api,refresh)
 const [tab,view]=useState('Technical'),[filter,set]=useState(filters),[offset,page]=useState(0)
 const [data,show]=useState(null),[modal,open]=useState(null),[error,warn]=useState(''),[note,tell]=useState('')
 const [busy,wait]=useState(false),[loading,load]=useState(true)
 const prompts=['Technical','HR','All prompts'].includes(tab)
 const params=new URLSearchParams(Object.entries({...filter,category:tab==='All prompts'?'':tab,offset}).filter(([,v])=>v!==''))
 const route=prompts?'/prep/questions?'+params:tab==='Results'?'/prep/results?offset='+offset:null
 useEffect(()=>{
  if(!route)return
  let live=true
  load(true)
  const timer=setTimeout(()=>api(route).then(result=>{
   if(!live)return
   if(offset&&!result.items.length){page(0);return}
   show(result)
  }).catch(e=>{if(live){warn(e.message);show(null)}}).finally(()=>{if(live)load(false)}),filter.q?250:0)
  return ()=>{live=false;clearTimeout(timer)}
 },[route,refresh])
 function change(next,state=''){
  view(next);set({...filters,state});page(0);warn('');tell('');if(next!==tab)show(null)
 }
 function bind(key){
  return {value:filter[key],onChange:e=>{set({...filter,[key]:e.target.value,...(key==='role'?{topic:''}:{})});page(0);warn('');tell('')}}
 }
 function select(key,label,items){
  return <select aria-label={label} {...bind(key)}><option value="">{label}</option>{items.map(item=><option key={item}>{item}</option>)}</select>
 }
 async function fetchModal(type,url,test){
  if(busy)return
  wait(true);warn('');tell('')
  try{open({type,value:await api(url),test})}catch(e){warn(e.message)}finally{wait(false)}
 }
 const start=test=>fetchModal('quiz','/prep/tests/'+test.id,test)
 const close=()=>{if(!busy){open(null);warn('')}}
 if(!s)return <p role={problem?'alert':'status'}>{problem||'Loading preparation…'}</p>
 const tracks=[...new Set(s.tracks.map(t=>t.track))]
 const topics=s.topics.filter(t=>tab!=='Technical'||t.topic!=='HR').filter(t=>!filter.role||s.tracks.some(r=>r.track===filter.role&&r.topic===t.topic))
 return <div className="prep">
  <Progress summary={s} open={(next,state)=>change(state?'All prompts':next,state)}/>
  <nav className="switches">{['Technical','HR','All prompts','Aptitude','Results','Progress'].map(name=>
   <button key={name} aria-pressed={tab===name} onClick={()=>change(name)}>{name}</button>)}</nav>
  {(problem||error)&&<p role="alert">{problem||error}</p>}{note&&<p role="status">{note}</p>}
  {prompts&&<section>
   <div className="spread"><h2>{tab==='HR'?'HR interview questions':'Question bank'}</h2>
    <button className="text-link" onClick={()=>change(tab)}>Clear filters</button></div>
   <div className="prep-filters">
    <label className="quick"><Search/><input aria-label="Search prompts" placeholder="Search prompts" type="search" maxLength={160} {...bind('q')}/></label>
    {tab!=='HR'&&select('role','All roles',tracks)}
    {tab!=='HR'&&select('topic','All topics',topics.map(t=>t.topic))}
    {select('state','All review states',['New','Practiced','Review','Ready'])}
   </div>
   <small>{loading?'Updating…':(data?.total??0)+' prompts'} · Write your answer, compare the guidance and rate your confidence.</small>
   {!data?.total&&!loading&&<p>No matching prompts. Try clearing the filters.</p>}
   {data?.items.map(item=><button className="feed" key={item.id} disabled={busy} onClick={()=>fetchModal('practice','/prep/questions/'+item.id)}>
    <span className="grow"><small>{item.topic} · {item.difficulty}</small><b>{item.prompt}</b></span>
    <span className={'pill '+({Ready:'green',Review:'violet',New:'neutral'})[item.state]}>{item.state}</span><ChevronRight/>
   </button>)}
   <Pager total={data?.total||0} {...{offset,page}}/>
  </section>}
  {tab==='Aptitude'&&<>
   <p>Each correct answer earns one point. Your best attempt per test counts toward your overall score. Tests are untimed.</p>
   <div className="exam-grid">{s.tests.map(t=><section key={t.id}><span className="eyebrow">{t.possible} questions</span>
    <h2>{t.title}</h2><p>{t.attempts?('Best '+t.best+' / '+t.possible+' · Attempts '+t.attempts):'Not attempted yet'}</p>
    <button disabled={busy} onClick={()=>start(t)}>{t.attempts?'Retake':'Start'} {t.title.toLowerCase()}</button>
   </section>)}</div></>}
  {tab==='Results'&&<section><h2>Attempt history</h2>
   {!data?.items.length&&<p>{loading?'Loading attempts…':'Submit an aptitude test to see your answers and explanations.'}</p>}
   {data?.items.map(r=><button className="feed" key={r.id} disabled={busy} onClick={()=>fetchModal('result','/prep/results/'+r.id)}>
    <span className="grow"><b>{r.title}</b><small>{new Date(r.submittedAt).toLocaleString(undefined,{timeZone:me.timezone})}</small></span>
    <strong>{r.earned} / {r.possible}</strong><ChevronRight/></button>)}
   <Pager total={data?.total||0} {...{offset,page}}/>
  </section>}
  {tab==='Progress'&&<section><h2>Practice by topic</h2><p>Self-review · {s.ready} marked ready out of {s.total} prompts.</p>
   {s.topics.map(t=><button key={t.topic} className="feed" onClick={()=>{change(t.topic==='HR'?'HR':'Technical');set({...filters,topic:t.topic==='HR'?'':t.topic})}}>
    <span className="grow"><b>{t.topic}</b><small>{t.practiced} practiced · {t.ready} ready</small></span>
    <progress aria-label={t.topic+' practiced'} value={t.practiced} max={t.total}/>{t.practiced}/{t.total}</button>)}
   <h2>Aptitude score · {percent(s.score)}</h2><p>{s.earned} best points out of {s.possible} available. Unattempted tests contribute zero. These results are for practice only.</p>
  </section>}
  {modal?.type==='practice'&&<PracticeCard api={api} item={modal.value} close={close} done={message=>{close();reload();tell(message)}}/>}
  {modal?.type==='quiz'&&<Aptitude api={api} test={modal.test} items={modal.value} close={close} finished={value=>{open({type:'result',value});reload()}}/>}
  {modal?.type==='result'&&<Result result={modal.value} close={close} retake={start} zone={me.timezone} {...{busy,error}}/>}
 </div>
}
