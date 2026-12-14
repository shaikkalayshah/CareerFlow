import React,{useEffect,useState} from 'react'
import {List,Table2,Columns3,Search,SlidersHorizontal,Download,Upload,Undo2,ChevronLeft,ChevronRight} from 'lucide-react'
import {statuses,priorities,modes,day} from './pipeline'
import {Status} from './Overview'

const initial={q:'',status:'',priority:'',workMode:'',source:'',from:'',to:'',sort:'recent'}
const sorts={recent:'Recently updated',newest:'Newest application',oldest:'Oldest application',company:'Company A–Z',deadline:'Earliest deadline',followUp:'Earliest follow-up',priority:'Highest priority',salary:'Highest salary'}
const views=[['list','List',List],['table','Table',Table2],['board','Board',Columns3]]
function Move({row,move}){
 return <select aria-label={'Status of '+row.companyName+' '+row.jobTitle} value={row.status} onChange={e=>move(row,e.target.value)}>
  {statuses.map(s=><option key={s}>{s}</option>)}
 </select>
}
export function Board({rows,move,edit}){
 const [hover,mark]=useState('')
 return <div className="lanes" aria-label="Application board">
  {statuses.map(status=>{
   const cards=rows.filter(row=>row.status===status)
   return <div key={status} className={'lane '+(hover===status?'over':'')} onDragOver={e=>{e.preventDefault();mark(status)}}
    onDrop={e=>{e.preventDefault();mark('');const row=rows.find(r=>r.id===e.dataTransfer.getData('text/plain'));if(row&&row.status!==status)move(row,status)}}>
    <div className="spread"><Status value={status}/><b>{cards.length}</b></div>
    {cards.map(row=><article key={row.id} draggable onDragStart={e=>{e.dataTransfer.setData('text/plain',row.id);e.dataTransfer.effectAllowed='move'}} onDragEnd={()=>mark('')}>
      <button className="role" onClick={()=>edit(row)}>{row.jobTitle}</button>
      <small>{row.companyName}{row.sample?' · Sample':''}</small>
      <p>{[row.priority&&row.priority+' priority',row.workMode,row.location].filter(Boolean).join(' · ')}</p>
      <Move row={row} move={move}/>
    </article>)}
    {!cards.length&&<small className="drop">Drop a card here</small>}
   </div>
  })}
 </div>
}
export function Tracker({api,bin,start,refresh,edit,move,restore,importFile}){
 const [view,switchView]=useState(start.view),[filters,filter]=useState({...initial,status:start.status||''})
 const [page,jump]=useState(0),[result,show]=useState(null),[error,warn]=useState(''),[busy,wait]=useState(true)
 const limit=view==='board'?100:20
 const params=new URLSearchParams(Object.entries({...filters,trash:bin}).filter(([,v])=>v!=='')).toString()
 const rangeError=Boolean(filters.from&&filters.to&&filters.from>filters.to)
 useEffect(()=>{
  if(rangeError)return
  let current=true
  wait(true);warn('')
  const delay=setTimeout(async()=>{
   try{
    const data=await api('/applications?'+params+'&limit='+limit+'&offset='+(page*limit))
    if(!current)return
    if(page&&data.length===0){jump(0);return}
    show({rows:data,total:data.total??data.length})
   }catch(e){if(current)warn(e.message)}
   finally{if(current)wait(false)}
  },filters.q||filters.source?280:0)
  return ()=>{current=false;clearTimeout(delay)}
 },[params,limit,page,refresh,rangeError])
 const bind=k=>({value:filters[k],onChange:e=>{filter({...filters,[k]:e.target.value});jump(0)}})
 function select(k,label,items){
  return <select aria-label={label} {...bind(k)}><option value="">{label}</option>{items.map(v=><option key={v}>{v}</option>)}</select>
 }
 const rows=result?.rows||[],total=result?.total||0
 const title=row=><button className="role" onClick={()=>edit(row)}>{row.jobTitle}</button>
 return <section className="tracker">
  <div className="spread">
   {!bin?<div className="switches">{views.map(([k,name,Icon])=><button key={k} aria-pressed={view===k} onClick={()=>{switchView(k);jump(0)}}><Icon/>{name}</button>)}</div>:<p>Applications can be restored for 30 days from deletion.</p>}
   <nav>{!bin&&<button className="secondary" onClick={importFile}><Upload/>Import CSV</button>}
    <a className="secondary" href={'/api/v1/applications/export?'+params} title="Download all matching non-sample records"><Download/>Export CSV</a></nav>
  </div>
  <div className="filters">
   <label className="quick"><Search/><input type="search" placeholder="Search roles, skills, tags…" aria-label="Search applications" maxLength={200} {...bind('q')}/></label>
   {select('status','All statuses',statuses)}
   <select aria-label="Sort by" {...bind('sort')}>{Object.entries(sorts).map(([id,s])=><option key={id} value={id}>{s}</option>)}</select>
  </div>
  <details><summary><SlidersHorizontal/>More filters</summary><div className="extra">
   {select('priority','All priorities',priorities)}{select('workMode','All work modes',modes)}
   <input placeholder="Source" maxLength={200} aria-label="Source" {...bind('source')}/>
   <label>Applied from<input type="date" {...bind('from')}/></label><label>Applied through<input type="date" {...bind('to')}/></label>
  </div></details>
  <div className="spread"><small>{busy?'Updating…':total+' records'} · CSV excludes samples</small><button className="text-link" onClick={()=>{filter(initial);jump(0)}}>Clear filters</button></div>
  {rangeError?<p role="alert">The start date must come before or on the end date.</p>:error?<p role="alert">{error}</p>:
    !result?<p role="status">Loading applications…</p>:!rows.length?<p>{bin?'No recoverable applications match.':'No applications match. Try clearing filters or add a role.'}</p>:
    view==='board'?<><p>Drag cards or use the status selector. Lane counts reflect this page.</p><Board {...{rows,edit,move}}/></>:
    view==='table'?<div className="table-scroll"><table><thead><tr>{['Company','Job title','Status','Priority','Applied','Location','Follow-up','Source'].map(h=><th key={h}>{h}</th>)}</tr></thead>
     <tbody>{rows.map(r=><tr key={r.id}><td>{r.companyName}{r.sample?' · Sample':''}</td><td>{title(r)}</td><td><Move row={r} move={move}/></td><td>{r.priority||'—'}</td><td>{day(r.submittedOn)}</td><td>{r.location||'—'}</td><td>{day(r.followUp)}</td><td>{r.source||'—'}</td></tr>)}</tbody></table></div>:
    rows.map(r=><article className="feed" key={r.id}>
     <span className="monogram">{r.companyName[0]}</span>
     <div className="grow">{bin?<b>{r.jobTitle}</b>:title(r)}<small>{[r.companyName,r.location,r.workMode,r.sample&&'Sample'].filter(Boolean).join(' · ')}</small>
      {bin?<small>Recover before {new Date(Date.parse(r.deletedAt)+30*86400000).toLocaleString()}</small>:<small>{r.submittedOn?'Applied '+day(r.submittedOn):'Unsubmitted'}{r.followUp?' · Follow up '+day(r.followUp):''}</small>}</div>
     {bin?<button onClick={()=>restore(r)}><Undo2/>Restore</button>:<Move row={r} move={move}/>}
    </article>)}
   {total>limit&&<nav className="pager"><button disabled={page===0||busy} onClick={()=>jump(page-1)}><ChevronLeft/>Previous</button> Page {page+1} of {Math.ceil(total/limit)}
    <button disabled={busy||(page+1)*limit>=total} onClick={()=>jump(page+1)}>Next<ChevronRight/></button></nav>}
 </section>
}
