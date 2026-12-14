import React,{useEffect,useState} from 'react'
import {Bell,Bookmark,BookmarkCheck,ChevronLeft,ChevronRight,Compass,ExternalLink,Flag,Plus,Search,SlidersHorizontal} from 'lucide-react'
import {Dialog} from './ApplicationEditor'
import {currencies} from './pipeline'
import './discovery.css'

const levels=['Entry-Level','Junior','Mid-Level','Senior','Lead','Manager','Director','Executive']
const types=['Full-Time','Part-Time','Contract','Internship','Freelance','Temporary']
const weights={Skills:45,Experience:20,Role:15,Location:10,Salary:10}
const empty={q:'',location:'',type:'',level:'',minSalary:''}
const date=(value,zone)=>new Date(value).toLocaleDateString('en-GB',{timeZone:zone,day:'numeric',month:'short',year:'numeric'})
function pay(r){
 if(!r.currency)return 'Annual salary unavailable'
 const fmt=new Intl.NumberFormat(r.currency==='INR'?'en-IN':'en-GB',{style:'currency',currency:r.currency,currencyDisplay:'code',maximumFractionDigits:0})
 return (r.salaryMin&&r.salaryMax?fmt.format(r.salaryMin)+' – '+fmt.format(r.salaryMax):r.salaryMax?'Up to '+fmt.format(r.salaryMax):'From '+fmt.format(r.salaryMin))+' / year'
}
function Source({row}){
 return row.source==='Jobicy'?<a className="source" rel="noopener noreferrer" target="_blank" href={row.url||'https://jobicy.com'}>Source · Jobicy</a>:<small>Fictional listing</small>
}
function Score({row}){
 return !row.available?<span className="pill red">Unavailable</span>:<span className="pill green">{row.match.score==null?'Match unavailable':row.match.score+'% match'}</span>
}
export function draft(row){
 const supported=currencies.includes(row.currency)
 return {companyName:row.company.slice(0,160),jobTitle:row.title.slice(0,180),status:'Saved',reference:row.id,workMode:'Remote',
  employmentType:row.type.slice(0,60),location:row.location.slice(0,160),postingUrl:row.url,source:row.source,
  description:row.description,experience:row.level,requiredSkills:row.skills,priority:'Medium',
  ...(supported?{salaryMin:row.salaryMin,salaryMax:row.salaryMax,currency:row.currency}:{})}
}
export function Breakdown({match}){
 return <div className="breakdown"><h2>Preference alignment</h2>
  <p>{match.score==null?'No comparable preferences.':match.score+' points earned · '+match.coverage+' of 100 points assessable.'} This estimates preference alignment, not hiring probability.</p>
  {Object.entries(weights).map(([name,n])=><div className="spread" key={name}><span>{name}</span>
   <b>{match.points[name]==null?'Unknown':match.points[name]} / {n}</b></div>)}
  <small>Unknown factors add no points. Skills are inferred from listing text. Salary uses the annual upper bound in your currency. Verify location eligibility on the original listing.</small>
  {match.matched.length>0&&<p>Shared skills · {match.matched.join(', ')}</p>}
  {match.missing.length>0&&<p>Not in your profile · {match.missing.join(', ')}</p>}
 </div>
}
function Preferences({prefs,close,save,error,busy}){
 return <Dialog title="Matching and alerts" close={close}><form onSubmit={e=>{
  e.preventDefault()
  const f=new FormData(e.currentTarget)
  save({level:f.get('level'),threshold:Number(f.get('threshold')),alerts:f.has('alerts')})
 }}>
  <p>Update your skills, roles, locations and expected salary in Profile. Choose a job level here to include experience in your matches.</p>
  <label>Target experience<select name="level" defaultValue={prefs.level}><option value="">No preference</option>{levels.map(l=><option key={l}>{l}</option>)}</select></label>
  <label className="check"><input type="checkbox" name="alerts" defaultChecked={prefs.alerts}/>Show daily in-app job alerts</label>
  <label>Minimum match percentage<input required type="number" name="threshold" defaultValue={prefs.threshold} min={0} max={100}/></label>
  <small>The dashboard shows matching roles each day in your profile time zone. No email is sent.</small>
  {error&&<p role="alert">{error}</p>}<button disabled={busy}>Save job preferences</button>
 </form></Dialog>
}
export function DailyJobs({api,refresh,visit}){
 const [data,show]=useState(null),[error,warn]=useState('')
 useEffect(()=>{
  let live=true
  api('/jobs/daily').then(d=>{if(live){show(d);warn('')}}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[refresh])
 async function dismiss(){
  try{await api('/jobs/daily/read','POST');show(old=>({...old,count:0}))}catch(e){warn(e.message)}
 }
 if(error)return <p role="alert">{error}</p>
 if(!data?.items.length)return null
 return <section className="daily-jobs">
  <div className="spread"><h2><Compass/>Today’s recommendations</h2><button className="text-link" onClick={()=>visit(null)}>Explore jobs</button></div>
  {data.count>0&&<div className="spread" role="status"><Bell/>{data.count} at or above your alert threshold<button className="text-link" onClick={dismiss}>Dismiss job alert</button></div>}
  {data.items.map(r=><div className="spread" key={r.id}><button className="role" onClick={()=>visit(r.id)}>{r.title} · {r.company}</button><Source row={r}/><Score row={r}/></div>)}
 </section>
}
export default function Discovery({api,me,refresh,reload,initial,track}){
 const [filter,set]=useState(empty),[offset,page]=useState(0),[view,mode]=useState(initial?'recommended':'explore')
 const [data,show]=useState(null),[row,open]=useState(null),[prefs,settings]=useState(false)
 const [error,warn]=useState(''),[note,tell]=useState(''),[busy,wait]=useState(false),[loading,load]=useState(true)
 const params=new URLSearchParams(Object.entries({...filter,view,offset}).filter(([,v])=>v!=='')).toString()
 useEffect(()=>{
  let live=true
  load(true)
  const timer=setTimeout(()=>api('/jobs?'+params).then(d=>{
   if(!live)return
   if(offset&&!d.items.length){page(0);return}
   show(d)
  }).catch(e=>{if(live){warn(e.message);show(null)}}).finally(()=>{if(live)load(false)}),filter.q||filter.location?280:0)
  return ()=>{live=false;clearTimeout(timer)}
 },[params,refresh])
 useEffect(()=>{
  if(!initial)return
  let live=true
  api('/jobs/'+initial).then(r=>{if(live)open(r)}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[initial])
 function bind(k){return {value:filter[k],onChange:e=>{set({...filter,[k]:e.target.value});page(0);warn('')}}}
 function close(){if(!busy){open(null);settings(false);warn('')}}
 async function act(fn){
  if(busy)return
  wait(true);warn('');tell('')
  try{await fn()}catch(e){warn(e.status===507?'Saved jobs limit reached. Remove a bookmark first.':e.message)}
  finally{wait(false)}
 }
 function detail(id){act(async()=>open(await api('/jobs/'+id)))}
 function bookmark(r){
  return <button disabled={busy} className="secondary" onClick={()=>act(async()=>{
   await api('/jobs/'+r.id+'/saved',r.saved?'DELETE':'PUT')
   if(row)open({...r,saved:!r.saved})
   tell(r.saved?'Bookmark removed.':'Job saved.');reload()
  })}>{r.saved?<><BookmarkCheck/>Remove bookmark</>:<><Bookmark/>Save job</>}</button>
 }
 function report(e){
  e.preventDefault()
  const category=new FormData(e.currentTarget).get('category')
  act(async()=>{
   await api('/jobs/'+row.id+'/report','POST',{category})
   open({...row,reported:true});reload()
  })
 }
 const choose=(key,items,label)=><select aria-label={label} {...bind(key)}><option value="">{label}</option>{items.map(v=><option key={v}>{v}</option>)}</select>
 return <>
  <div className="spread"><div className="switches">{['explore','recommended','saved'].map((k,i)=><button key={k} aria-pressed={view===k} onClick={()=>{page(0);mode(k);warn('');tell('')}}>{['Explore','Recommended','Saved jobs'][i]}</button>)}</div>
   <button disabled={!data} className="secondary" onClick={()=>{warn('');settings(true)}}><SlidersHorizontal/>Matching and alerts</button></div>
  <section className="job-filters">
   <div className="filters"><label className="quick"><Search/><input type="search" aria-label="Search jobs" placeholder="Role, company or skill" maxLength={200} {...bind('q')}/></label>
    <input aria-label="Location" maxLength={200} placeholder="Location" {...bind('location')}/>{choose('type',types,'All job types')}</div>
   <div className="extra">{choose('level',levels,'All levels')}<input type="number" min={0} aria-label="Minimum annual salary" placeholder={'Min annual salary · '+me.currency} {...bind('minSalary')}/>
    <button className="text-link" onClick={()=>{set(empty);page(0);warn('')}}>Clear filters</button></div>
   {data&&<small>{data.feedState} · {data.source==='Jobicy'?'Remote listings from Jobicy':'Practice data only'}{data.lastSync?' · '+new Date(data.lastSync).toLocaleString(undefined,{timeZone:me.timezone}):''} · {data.savedCount}/{data.limitSaved} saved</small>}
  </section>
  {error&&!row&&!prefs&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
  {data?.feedState==='Feed disabled'&&<p>The live feed is off. The server operator can enable Jobicy in the development configuration.</p>}
  {loading&&!data?<p role="status">Loading jobs…</p>:data&&<>
   <p>{data.total} {data.total===1?'result':'results'} · Match scores reflect preferences, not hiring probability.</p>
   {!data.total&&<p>{view==='saved'?'No bookmarks match. Save a role from Explore.':view==='recommended'?'No matching roles. Check your profile and filters.':'No roles available for these filters.'}</p>}
   <div className="job-grid" aria-busy={loading}>{data.items.map(r=><section key={r.id}>
    <div className="spread"><Source row={r}/><Score row={r}/></div>
    <button className="role" disabled={busy} onClick={()=>detail(r.id)}>{r.title}</button>
    <strong>{r.company}</strong><p>Remote · {r.location||'Eligibility unspecified'}</p>
    <small>{[r.type,r.level,pay(r)].filter(Boolean).join(' · ')}</small>
    <p>{r.skills||'Skills unspecified'}</p>
    <nav><button disabled={busy} onClick={()=>detail(r.id)}>Details</button>{(r.available||r.saved)&&bookmark(r)}</nav>
   </section>)}</div>
   {data.total>12&&<nav className="pager"><button disabled={loading||offset===0} onClick={()=>page(offset-12)}><ChevronLeft/>Previous</button>{offset/12+1} / {Math.ceil(data.total/12)}<button disabled={loading||offset+12>=data.total} onClick={()=>page(offset+12)}>Next<ChevronRight/></button></nav>}
  </>}
  {prefs&&data&&<Preferences {...{close,error,busy}} prefs={data.preferences} save={values=>act(async()=>{await api('/jobs/preferences','PUT',values);settings(false);reload();tell('Job preferences saved.')})}/>}
  {row&&<Dialog title={row.title} close={close}><div className="job-detail">
   <div className="spread"><strong>{row.company}</strong><Source row={row}/><Score row={row}/></div>
   <p>Remote · {row.location||'Location unspecified'} · {row.type} · {row.level}</p>
   <p>{pay(row)}</p>
   <small>Posted {date(row.publishedAt,me.timezone)} · {row.expiresAt?'Listed until '+date(row.expiresAt,me.timezone):'Expiry unknown'}</small>
   {!row.available&&<p>This listing expired or left the current feed. Application links are disabled.</p>}
   {error&&<p role="alert">{error}</p>}
   <nav>{(row.saved||row.available)&&bookmark(row)}
    {row.available&&row.url&&<a className="secondary" href={row.url} target="_blank" rel="noopener noreferrer">Apply on Jobicy<ExternalLink/></a>}
    {row.available&&<button onClick={()=>{close();track(draft(row))}}><Plus/>Track application</button>}</nav>
   <small>Tracking creates a draft for your review. It does not apply for you.</small>
   <Breakdown match={row.match}/>
   <h2>About the role</h2><p>{row.description||'No description provided.'}</p>
   {row.reported?<p role="status">Report recorded for review.</p>:<form onSubmit={report}><label>Report a suspicious job<select name="category" required defaultValue=""><option value="">Choose a reason</option>
    {['Payment requested','Misleading details','Suspicious link','Closed position','Other'].map(c=><option key={c}>{c}</option>)}</select></label>
    <button className="secondary" disabled={busy}><Flag/>Submit report</button></form>}
  </div></Dialog>}
 </>
}
