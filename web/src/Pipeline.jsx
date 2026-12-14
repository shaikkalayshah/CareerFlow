import Assistant from "./Assistant"
import React,{useEffect,useState} from 'react'
import Interviews,{NextInterview,Reminders} from "./Interviews"
import Discovery,{DailyJobs} from "./Discovery"
import Preparation,{PrepWidget} from "./Preparation"
import Offers from "./Offers"
import Analytics from "./Analytics"
import {Inbox} from "./Inbox"
import {Bell,Sparkles,ChartColumn,Gift,GraduationCap,Compass,FileText,CalendarDays,LayoutDashboard,BriefcaseBusiness,Trash2,UserRound,ShieldCheck,Monitor,LockKeyhole,Plus,PanelLeft,Menu,RefreshCw} from 'lucide-react'
import Resumes from './Resumes'
import Overview from './Overview'
import {Tracker} from './Tracker'
import ApplicationEditor,{CsvImport} from './ApplicationEditor'
import {payload} from './pipeline'
import './pipeline.css'

const links=[
 ['home','Dashboard',LayoutDashboard],['jobs','Applications',BriefcaseBusiness],['interviews','Interviews',CalendarDays],['bin','Recycle bin',Trash2],
 ['discover','Find jobs',Compass],['resumes','Resumes',FileText],['prep','Preparation',GraduationCap],['offers','Offers',Gift],['analytics','Analytics',ChartColumn],['assistant','Career assistant',Sparkles],['profile','Profile',UserRound],['security','Security',ShieldCheck],['sessions','Sessions',Monitor],['privacy','Privacy',LockKeyhole]
]
export default function Pipeline({me,api,navigate,review,refresh,children}){
 const [page,set]=useState('home'),[start,init]=useState({view:'list'}),[compact,fold]=useState(false),[menu,toggle]=useState(false)
 const [record,edit]=useState(null),[data,show]=useState(null),[tick,bump]=useState(0)
 const [error,warn]=useState(''),[note,tell]=useState('')
 const [initial,target]=useState(null)
 function interviews(id){visit('interviews');target(id||null)}
 const [score,scored]=useState(null)
 function report(row,value){scored(last=>value==null?(last?.id===row.id?null:last):{id:row.id,label:row.label,value})}
 const reload=()=>bump(n=>n+1)
 const close=()=>edit(null)
 const update=message=>{warn('');tell(message);close();reload()}
 const act=async fn=>{warn('');tell('');try{await fn()}catch(e){warn(e.message)}}
 function go(view,status){
  init({view,status});set('jobs');toggle(false);warn('')
 }
 function visit(id){
  target(null);toggle(false);warn('');tell('')
  if(id==='sessions')review()
  else if(id==='jobs')go('list')
  else if(['home','interviews','discover','prep','resumes','bin','offers','analytics','assistant'].includes(id)){set(id);init({view:'list'})}
  else navigate(id)
 }
 useEffect(()=>{
  if(record)return
  const check=()=>{if(!document.hidden)reload()}
  const timer=setInterval(check,30000)
  window.addEventListener('focus',check)
  return ()=>{clearInterval(timer);window.removeEventListener('focus',check)}
 },[record])
 useEffect(()=>{
  if(page!=='home')return
  let current=true
  api('/dashboard').then(d=>{if(current){show(d);warn('')}}).catch(e=>{if(current)warn(e.message)})
  return ()=>{current=false}
 },[page,tick,refresh])
 async function save(row,moving=false){
  const path='/applications'+(row.id?'/'+row.id:'')
  const send=suffix=>api(path+suffix,row.id?'PUT':'POST',payload(row),row.revision)
  try{await send('')}
  catch(e){
   if(e.code!=='SIMILAR_ROLE')throw e
   if(!confirm('You already track this company and role. Save another application?'))return
   await send('?confirmDuplicate=true')
  }
  if(!row.id)go('list')
  update(moving?'Moved to '+row.status+'.':'Application saved.')
 }
 async function remove(row){
  if(!confirm('Move this application to the recycle bin for 30 days?'))return
  await api('/applications/'+row.id,'DELETE',undefined,row.revision)
  update('Application moved to the recycle bin.')
 }
 const [inbox,receive]=useState(null),[offset,pageInbox]=useState(0)
 useEffect(()=>{
  let current=true
  api('/notifications?offset='+offset).then(result=>{if(current)receive(result)}).catch(e=>{if(current)warn(e.message)})
  return ()=>{current=false}
 },[tick,refresh,offset])
 const title=page==='inbox'?'Notifications':links.find(([id])=>id===page)[1]
 const buttons=links.map(([id,name,Icon])=><button key={id} title={name} aria-label={name} aria-current={page===id?'page':undefined} onClick={()=>visit(id)}><Icon/><span>{name}</span></button>)
 return <div className={'shell'+(compact?' compact':'')+(menu?' expanded':'')}>
  <aside><button className="icon collapse" aria-label="Toggle sidebar" onClick={()=>fold(!compact)}><PanelLeft/></button>{buttons}</aside>
  <div className="content">
   <div className="crumb"><button className="icon mobile" aria-label="Menu" aria-expanded={menu} onClick={()=>toggle(!menu)}><Menu/></button>Workspace / {title}
    <button className="icon inbox-bell" aria-label="Notifications" title="Notifications" onClick={()=>{set('inbox');toggle(false);pageInbox(0);reload()}}><Bell/>{inbox?.unread>0&&<strong>{inbox.unread}</strong>}</button>
    <button className="icon" aria-label="Refresh"  onClick={reload}><RefreshCw/></button></div>
   <div className="spread heading"><h1>{page==='home'?'Welcome, '+me.name.split(' ')[0]:title}</h1>
    <button onClick={()=>edit({status:'Applied',priority:'Medium',currency:me.currency})}><Plus/>Add application</button></div>
   {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
   <Reminders api={api} zone={me.timezone} refresh={tick+refresh} visit={interviews}/>
   {page==='home'&&<NextInterview total={data?.upcoming} api={api} zone={me.timezone} refresh={tick+refresh} visit={interviews}/>}
   {page==='home'&&score&&<section className="next-round spread"><h2>Estimated keyword alignment · {score.label}</h2><strong>{score.value}%</strong><button className="secondary" onClick={()=>visit('resumes')}>View resumes</button></section>}
   {page==='inbox'?inbox?<Inbox {...{api,me,inbox,offset,pageInbox,reload}} refresh={tick+refresh}/>:<p role="status">Loading notifications…</p>:page==='assistant'?<Assistant api={api} refresh={tick+refresh}/>:page==='offers'?<Offers {...{api,me,reload}} refresh={tick+refresh}/>:
    page==='analytics'?<Analytics api={api} refresh={tick+refresh} profile={()=>navigate('profile')}/>:
    page==='prep'?<Preparation {...{api,me,reload}} refresh={tick+refresh}/>:page==='discover'?<Discovery {...{api,me,initial,reload}} track={edit} refresh={tick+refresh}/>:page==='resumes'?<Resumes report={report} api={api} me={me} refresh={tick+refresh} reload={reload}/>:page==='interviews'?<Interviews api={api} zone={me.timezone} initial={initial} refresh={tick+refresh} reload={reload}/>:page==='home'?(data?<Overview analytics={()=>visit("analytics")} {...{data,go,me}} profile={()=>navigate('profile')} open={id=>act(async()=>edit(await api('/applications/'+id)))}/>:!error&&<p role="status">Loading dashboard…</p>):
    <Tracker key={page} api={api} start={start} bin={page==='bin'} refresh={tick+refresh} edit={edit}
     move={(row,status)=>act(()=>save({...row,status},true))} importFile={()=>edit('csv')}
     restore={row=>act(async()=>{await api('/trash/'+row.id+'/restore','POST');update('Application restored.')})}/>}
   {page==='home'&&<section className="next-round spread"><h2><Sparkles/>Practice an answer or plan your next application</h2>
    <button className="secondary" onClick={()=>visit('assistant')}>Open career assistant</button></section>}
   {page==='home'&&<PrepWidget api={api} refresh={tick+refresh} visit={()=>visit('prep')}/>}
   {page==='home'&&<DailyJobs api={api} refresh={tick+refresh} visit={id=>{visit('discover');target(id)}}/>}
   {children}
  </div>
  <nav className="bottom">{buttons.slice(0,4)}</nav>
  {record==='csv'?<CsvImport api={api} close={close} done={n=>update(n+' applications imported.')}/>:record&&<ApplicationEditor {...{record,me,api,close,save,remove}}/>}
 </div>
}
