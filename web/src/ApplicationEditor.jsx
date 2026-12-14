import React,{useState,useEffect,useRef} from 'react'
import {X,Trash2,History,Save} from 'lucide-react'
import {groups,labels,payload,day} from './pipeline'

export function Dialog({title,close,children}){
 const ref=useRef(null)
 useEffect(()=>{
  const dialog=ref.current
  dialog.showModal()
  return ()=>dialog.close()
 },[])
 return <dialog className="cf-dialog" aria-labelledby="dialog-title" ref={ref} onCancel={e=>{e.preventDefault();close()}}>
  <div className="dialog-top"><h2 id="dialog-title">{title}</h2><button type="button" aria-label="Close" className="icon" onClick={close}><X/></button></div>
  {children}
 </dialog>
}

export default function ApplicationEditor({record,me,api,close,save,remove}){
 const [form,set]=useState(record),[events,history]=useState([]),[versions,options]=useState([])
 const [error,warn]=useState(''),[busy,wait]=useState(false),[tab,view]=useState('details'),[problem,issue]=useState('')
 useEffect(()=>{
  let current=true
  api('/resume-versions').then(data=>{if(current)options(data)}).catch(()=>{})
  if(record.id)api('/applications/'+record.id+'/history').then(data=>{if(current)history(data)}).catch(e=>{if(current)issue(e.message)})
  return ()=>{current=false}
 },[record.id])
 async function act(fn){
  if(busy)return
  wait(true);warn('')
  try{await fn()}catch(e){warn(e.message)}finally{wait(false)}
 }
 function submit(e){
  e.preventDefault()
  const row=payload(form)
  if(!row.companyName||!row.jobTitle){warn('Enter a company and job title.');return}
  if(row.firstResponseOn&&(!row.submittedOn||row.firstResponseOn<row.submittedOn)){warn('Enter an application date on or before the first response.');return}
  if(row.salaryMin!=null&&row.salaryMax!=null&&Number(row.salaryMin)>Number(row.salaryMax)){warn('Maximum salary must be at least the minimum.');return}
  act(()=>save({...row,id:record.id,revision:record.revision}))
 }
 function field([key,title,type,max]){
  const props={name:key,required:['companyName','jobTitle','status'].includes(key),value:form[key]??'',
    onChange:e=>set({...form,[key]:e.target.value})}
  const list={resumeVersion:'versions',employmentType:'employment',source:'sources'}[key]
  return <label key={key} className={type==='textarea'?'wide':''}>{title}{props.required?' *':''}
   {Array.isArray(type)?<select {...props}>{!props.required&&<option value="">Unspecified</option>}{type.map(t=><option key={t}>{t}</option>)}</select>:
    type==='textarea'?<textarea {...props} rows={key==='description'?5:2} maxLength={max}/>:
    <input {...props} type={type} maxLength={max} list={list} placeholder={key==='resumeVersion'?'e.g. Backend v2':type==='url'?'https://':undefined}
     {...(type==='number'?(key==='rating'?{min:1,max:5,step:1}:{min:0,max:9999999999999.99,step:'0.01'}):{})}/>}
  </label>
 }
 return <Dialog title={record.id?'Application details':'Add application'} close={()=>{if(!busy)close()}}>
  {record.id&&<div className="switches"><button onClick={()=>view('details')} aria-pressed={tab==='details'}>Details</button>
   <button onClick={()=>view('history')} aria-pressed={tab==='history'}><History/>Timeline</button></div>}
  {tab==='history'?<div className="timeline">
   {problem&&<p role="alert">{problem}</p>}
   {events.map(e=><article key={e.revision+e.event+e.changed_at}><strong>{e.event.replaceAll('_',' ').toLowerCase()} · {e.previous_status&&e.previous_status!==e.status?e.previous_status+' → ':''}{e.status}</strong>
    <div>{e.changed_fields?.split(', ').map(k=>labels[k]||k).join(', ')}</div>
    <small>{new Date(e.changed_at).toLocaleString(undefined,{timeZone:me.timezone})} · Revision {e.revision}</small></article>)}
   </div>:<form onSubmit={submit}>
   {record.sample&&<p className="sample-note">This fictional record is excluded from personal metrics and CSV downloads.</p>}
   <datalist id="versions">{versions.map(v=><option key={v} value={v}/>)}</datalist>
   <datalist id="employment">{['Full-time','Part-time','Internship','Contract','Freelance'].map(v=><option key={v} value={v}/>)}</datalist>
   <datalist id="sources">{['LinkedIn','Company careers','Naukri','Referral','Campus','Indeed'].map(v=><option key={v} value={v}/>)}</datalist>
   {groups.map(([name,items],index)=><fieldset key={name}><legend>{name}</legend><div className="pair">{items.map(field)}</div>
    {index===1&&<small>For submitted roles, a blank application date keeps the original date or uses today. Choose an existing version label to link its PDF, or enter a new label to attach a file later in Resumes.</small>}</fieldset>)}
   <div className="dialog-actions">{error&&<p role="alert">{error}</p>}<nav>
    {record.id&&<button className="secondary" type="button" disabled={busy} onClick={()=>act(()=>remove(record))}><Trash2/>Delete</button>}
    <button type="button" className="secondary" disabled={busy} onClick={close}>Cancel</button>
    <button disabled={busy}><Save/>{busy?'Saving…':'Save application'}</button>
   </nav></div>
  </form>}
 </Dialog>
}

export function CsvImport({api,close,done}){
 const [file,setFile]=useState(null),[result,show]=useState(null),[error,warn]=useState(''),[busy,wait]=useState(false)
 const [key,change]=useState('')
 async function submit(e){
  e.preventDefault()
  if(!file||busy)return
  wait(true);warn('')
  try{
   const data=new FormData();data.set('file',file)
   const preview=!result||result.errors.length>0
   const report=await api('/applications/import?dryRun='+preview+'&confirmDuplicate='+Boolean(result?.warnings.length),'POST',data,null,{'Idempotency-Key':key})
   if(report.imported)done(report.imported)
   else show(report)
  }catch(e){warn(e.message)}finally{wait(false)}
 }
 const preview=!result||result.errors.length>0
 return <Dialog title="Import applications" close={()=>{if(!busy)close()}}>
  <form onSubmit={submit}><p>Choose a UTF-8 CSV up to 1 MB and 500 records. Include companyName, jobTitle and status. Use YYYY-MM-DD for dates.</p>
   <a download="careerflow-template.csv" href={'data:text/csv;charset=utf-8,'+encodeURIComponent(Object.keys(labels).join(',')+'\r\n')}>Download blank template</a>
   <label>CSV file<input required type="file" disabled={busy} accept=".csv,text/csv" onChange={e=>{setFile(e.target.files[0]);change(crypto.randomUUID());show(null);warn('')}}/></label>
   {result&&<div aria-live="polite"><strong>{result.rows} records · {result.errors.length} errors · {result.warnings.length} warnings</strong>
    {result.errors.length>0&&<p>Nothing was imported. Correct the file and choose it again.</p>}
    <div className="log">{[...result.errors,...result.warnings].map((s,i)=><p key={i}>{s}</p>)}</div></div>}
   {error&&<p role="alert">{error}</p>}
   <button disabled={busy||!file||file.size>1048576}>{busy?'Working…':preview?'Check file':result.warnings.length?'Import including similar roles':'Import '+result.rows+(result.rows===1?' record':' records')}</button>
   {file?.size>1048576&&<p role="alert">File exceeds 1 MB.</p>}
  </form>
 </Dialog>
}
