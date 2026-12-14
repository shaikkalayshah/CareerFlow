import React,{useEffect,useState} from 'react'
import {FileText,FilePlus2,Upload,Download,LockKeyhole,Trash2,Link2,ScanSearch} from 'lucide-react'
import {Dialog} from './ApplicationEditor'
import {ChooseApplication} from './RoundEditor'
import {payload} from './pipeline'
import './resumes.css'

const sections=[['summary','Professional summary',1500],['skills','Skills',1000],['experience','Experience',5000],['projects','Projects',4000],['education','Education',2500]]
const path=r=>'/resumes/'+r.id
const download=r=>'/api/v1'+path(r)+'/file'
export function CreateResume({api,build,collection,collections,close,done}){
 const [busy,wait]=useState(false),[error,warn]=useState('')
 async function save(e){
  e.preventDefault()
  if(busy)return
  const data=new FormData(e.currentTarget)
  if(!build&&data.get('file').size>5242880){warn('PDF exceeds 5 MB.');return}
  wait(true);warn('')
  try{
   const row=await api(build?'/resumes/build':'/resumes','POST',build?Object.fromEntries(data):data)
   done(row)
  }catch(e){
   warn(({409:'That version label already has a PDF. Choose a new label.',413:'PDF exceeds 5 MB.',422:build?'The builder supports Western European text. Try removing unsupported characters or upload a PDF.':'Choose a valid, unencrypted PDF without active content or forms, up to 20 pages.',507:'Your file limit has been reached.'})[e.status]||e.message)
  }finally{wait(false)}
 }
 return <Dialog title={build?'Resume builder':'Upload PDF'} close={()=>{if(!busy)close()}}>
  <form onSubmit={save}>
   <div className="pair"><label>Collection<input name="collection" defaultValue={collection} required maxLength={80} list="collections" placeholder="Backend"/></label>
    <label>Version label<input name="label" required maxLength={120} placeholder="Backend v2"/></label></div>
   <datalist id="collections">{collections.map(name=><option key={name} value={name}/>)}</datalist>
   <small>Use a collection to group revisions. Reusing a fileless label attaches this PDF to all applications with that label.</small>
   {build?<><p>Enter your own details. Sections left blank are omitted. The built-in font supports Western European text.</p>
    <label>Full name<input name="name" required maxLength={100}/></label>
    <label>Contact line<input name="contact" required maxLength={200} placeholder="Email · Phone · City"/></label>
    {sections.map(([key,label,max])=><label key={key}>{label}<textarea name={key} maxLength={max} rows={3}/></label>)}</>:
    <label>PDF file · 5 MB maximum<input name="file" type="file" required accept=".pdf,application/pdf"/></label>}
   <div className="dialog-actions">{error&&<p role="alert">{error}</p>}<nav><button type="button" className="secondary" disabled={busy} onClick={close}>Cancel</button>
    <button disabled={busy}>{busy?'Processing…':build?'Create PDF':'Save PDF'}</button></nav></div>
  </form>
 </Dialog>
}
function Preview({row,close}){
 const [page,jump]=useState(1),[error,warn]=useState(false)
 function go(n){warn(false);jump(n)}
 return <Dialog title={row.label} close={close}><div className="pdf-view">
  <nav><button className="secondary" disabled={page===1} onClick={()=>go(page-1)}>Previous</button>
   <span>{page} / {row.pages}</span><button className="secondary" disabled={page===row.pages} onClick={()=>go(page+1)}>Next</button>
   <a className="secondary" href={download(row)}><Download/>Download PDF</a></nav>
  {error?<p role="alert">Preview unavailable. Try downloading the PDF.</p>:<img key={page} alt={row.label+' page '+page} onError={()=>warn(true)} src={'/api/v1'+path(row)+'/pages/'+page}/>}
 </div></Dialog>
}
export function Matcher({row,api,close,initial='',report}){
 const [input,set]=useState(initial),[result,show]=useState(null),[error,warn]=useState(''),[busy,wait]=useState(false),[pick,choose]=useState(false)
 async function run(e){
  e.preventDefault();wait(true);warn('')
  try{const data=await api(path(row)+'/match','POST',{keywords:input});show(data);report(row,data.score)}
  catch(e){warn(e.status===400?'Enter at most 100 keywords of 120 characters each.':e.message)}
  finally{wait(false)}
 }
 return <Dialog title={'Keyword check · '+row.label} close={close}>
  {pick?<ChooseApplication api={api} choose={r=>{set(r.requiredSkills||'');show(null);choose(false);warn(r.requiredSkills?'':'This role has no required skills. Enter them below.')}}/>:
  <form onSubmit={run}>
   <p>Estimated keyword alignment only. Employer ATS results may differ. This check uses literal text and does not use external AI.</p>
   <button type="button" className="secondary" disabled={busy} onClick={()=>choose(true)}>Use skills from an application</button>
   <label>Required keywords<textarea rows="4" value={input} disabled={busy} onChange={e=>{set(e.target.value);show(null)}} maxLength={4000} placeholder="Java, Spring Boot, SQL"/></label>
   <small>Separate up to 100 skills with commas, semicolons or line breaks. Each unique skill counts once.</small>
   {error&&<p role="alert">{error}</p>}
   <button disabled={busy}>{busy?'Checking…':'Check alignment'}</button>
   {result&&<div aria-live="polite" className="alignment">
    <strong>{result.score==null?'Score unavailable':result.score+'% alignment'}</strong>
    {!result.readable?<p>No readable text. Upload a text-based PDF.</p>:result.score==null?<p>Enter required keywords to calculate a score.</p>:
    <><p>Matched {result.matched.length} of {result.matched.length+result.missing.length}</p>
     <h2>Matched keywords</h2><p>{result.matched.join(', ')||'None'}</p>
     <h2>Missing keywords</h2><p>{result.missing.join(', ')||'None'}</p>
     <small>Only add skills you can demonstrate. A missing phrase may simply be worded differently.</small></>}
   </div>}
  </form>}
 </Dialog>
}
export default function Resumes({api,me,refresh,reload,report}){
 const [library,show]=useState(null),[error,warn]=useState(''),[note,tell]=useState(''),[modal,open]=useState(null)
 const [linkError,problem]=useState(''),[saving,wait]=useState(false)
 useEffect(()=>{
  let live=true
  api('/resumes').then(r=>{if(live)show(r)}).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[refresh])
 const items=library?.items||[],full=!library||items.length>=library.limit
 const collections=[...new Set(items.map(r=>r.collection))]
 function close(){open(null);problem('')}
 function done(r){reload();tell('Saved '+r.label+'.');warn('');open({type:'preview',row:r})}
 async function remove(r){
  if(!confirm('Permanently delete '+r.label+'? This cannot be undone.'))return
  try{await api(path(r),'DELETE');reload();tell('Version deleted.');warn('');report(r,null)}
  catch(e){warn(e.status===409?'Unlink this version from active and recycled applications first.':e.message)}
 }
 async function link(app){
  if(saving)return
  if(app.resumeVersion&&app.resumeVersion!==modal.row.label&&!confirm('Replace '+app.resumeVersion+' on this application?'))return
  wait(true)
  try{
   await api('/applications/'+app.id,'PUT',payload({...app,resumeVersion:modal.row.label}),app.revision)
   tell('Linked '+modal.row.label+' to '+app.companyName+' · '+app.jobTitle+'.');reload();close()
  }catch(e){problem(e.message)}finally{wait(false)}
 }
 return <>
  <section className="vault spread">
   <div><h2><LockKeyhole/>Private library</h2><p>{library?items.length+' of '+library.limit+' PDFs':'Loading…'} · 5 MB each · 20 pages per file</p></div>
   <nav><button disabled={full} className="secondary" onClick={()=>open({type:'build'})}><FilePlus2/>Resume builder</button>
    <button disabled={full} onClick={()=>open({type:'upload'})}><Upload/>Upload PDF</button></nav>
  </section>
  {library&&full&&<p>Delete an unused file to make room for another version.</p>}
  {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
  {library&&!items.length&&<section className="resume-empty"><FileText/><h2>Create your first resume</h2><p>Upload a PDF or build one from your own experience. Keep versions together by giving them the same collection name.</p></section>}
  {collections.map(name=><section className="resume-group" key={name}>
   <div className="spread"><h2><FileText/>{name}</h2><button disabled={full} className="text-link" onClick={()=>open({type:'upload',collection:name})}>Add version</button></div>
   {items.filter(r=>r.collection===name).sort((a,b)=>b.version-a.version).map(r=><article key={r.id}>
    <div className="spread"><button className="role" onClick={()=>open({type:'preview',row:r})}>{r.label}</button><span className="pill green">Version {r.version}</span></div>
    <small>{new Date(r.createdAt).toLocaleDateString('en-GB',{timeZone:me.timezone})} · {r.pages} {r.pages===1?'page':'pages'} · {Math.ceil(r.size/1024)} KB · {r.links} linked</small>
    {!r.readable&&<p>Text unavailable for matching.</p>}
    <nav><button className="secondary" onClick={()=>open({type:'preview',row:r})}>Preview</button>
     <a className="secondary" href={download(r)}><Download/>Download</a>
     <button className="secondary" onClick={()=>open({type:'match',row:r})}><ScanSearch/>Keyword check</button>
     <button className="secondary" onClick={()=>open({type:'link',row:r})}><Link2/>Link application</button>
     <button className="icon" aria-label={'Delete '+r.label} onClick={()=>remove(r)}><Trash2/></button></nav>
   </article>)}
  </section>)}
  {modal?.type==='link'&&<Dialog title={'Link '+modal.row.label} close={close}>{linkError&&<p role="alert">{linkError}</p>}<ChooseApplication api={api} choose={link}/></Dialog>}
  {modal?.type==='preview'&&<Preview row={modal.row} close={close}/>}
  {modal?.type==='match'&&<Matcher row={modal.row} api={api} close={close} report={report}/>}
  {['build','upload'].includes(modal?.type)&&<CreateResume {...{api,close,done,collections}} collection={modal.collection||''} build={modal.type==='build'}/>}
 </>
}
