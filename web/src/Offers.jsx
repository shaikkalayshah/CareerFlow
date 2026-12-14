import React,{useEffect,useState} from 'react'
import {Plus,SlidersHorizontal,Scale,Trash2} from 'lucide-react'
import {Salary,OfferEditor,Weights,Comparison} from './OfferDialogs'
import {money,mark} from './offerMath'
import './outcomes.css'

export default function Offers({api,me,refresh,reload}){
 const [calculator,calc]=useState(false),[data,show]=useState(null),[offset,page]=useState(0)
 const [selected,select]=useState([]),[modal,open]=useState(null),[busy,wait]=useState(false)
 const [error,warn]=useState(''),[note,tell]=useState('')
 useEffect(()=>{
  let live=true
  api('/offers?limit=12&offset='+offset).then(d=>{
   if(!live)return
   if(!d.items.length&&offset){page(0);return}
   show(d)
  }).catch(e=>{if(live)warn(e.message)})
  return ()=>{live=false}
 },[offset,refresh])
 function close(){open(null)}
 function done(text){close();reload();tell(text);warn('')}
 async function compare(){
  wait(true);warn('');tell('')
  try{open({type:'comparison',data:await api('/offers/compare','POST',{ids:selected})})}
  catch(e){warn(e.message);select([])}finally{wait(false)}
 }
 async function remove(row){
  if(!confirm('Permanently delete the offer from '+row.company+' and its ratings?'))return
  wait(true)
  try{await api('/offers/'+row.id,'DELETE',undefined,row.revision);select(selected.filter(id=>id!==row.id));done('Offer deleted.')}
  catch(e){warn(e.message)}finally{wait(false)}
 }
 return <div className="offers">
  <div className="spread"><div className="switches"><button aria-pressed={!calculator} onClick={()=>calc(false)}>My offers</button>
   <button aria-pressed={calculator} onClick={()=>calc(true)}>Salary calculator</button></div>
   <button onClick={()=>open({type:'edit',record:{}})}><Plus/>Add offer</button></div>
  {error&&<p role="alert">{error}</p>}{note&&<p role="status">{note}</p>}
  {calculator?<Salary api={api} currency={me.currency}/>:!data?(!error&&<p>Loading offers…</p>):<>
   <div className="spread offer-bar"><p>{data.total} offers · Select two to five to compare.</p>
    <nav><button className="secondary" onClick={()=>open({type:'weights'})}><SlidersHorizontal/>Adjust weights</button>
     <button disabled={selected.length<2||busy} onClick={compare}><Scale/>Compare ({selected.length})</button>
     {!!selected.length&&<button className="text-link" onClick={()=>select([])}>Clear selection</button>}</nav></div>
   {!data.total&&<section><h2>Record your first offer</h2><p>Add the compensation breakdown and deadline. You can rate the offer later.</p></section>}
   <div className="offer-grid">{data.items.map(r=><section key={r.id}>
    <div className="spread"><label className="check"><input type="checkbox" aria-label={'Compare '+r.company+' '+r.title} checked={selected.includes(r.id)}
     disabled={selected.length>=5&&!selected.includes(r.id)} onChange={e=>select(e.target.checked?[...selected,r.id]:selected.filter(id=>id!==r.id))}/>{r.company}</label>
     <span className="pill green">{mark(r.score)}</span></div>
    <h2>{r.title}</h2><small>{[r.workMode,r.location].filter(Boolean).join(' · ')}</small>
    <strong className="offer-pay">{money(r.ctc,r.currency)}</strong>
    <small>Annual CTC {r.currency==='INR'?'· '+Number((r.ctc/100000).toFixed(4))+' LPA':''}</small>
    <p>Est. monthly take-home · {money(r.estimate?.monthly,r.currency)}</p>
    {r.deadline&&<p className={r.deadline<data.today?'expired':''}>{r.deadline<data.today?'Deadline passed':'Accept by'} · {r.deadline}</p>}
    <nav><button className="secondary" onClick={()=>open({type:'edit',record:r})}>Edit offer</button>
     <button className="icon" disabled={busy} aria-label={'Delete offer from '+r.company} onClick={()=>remove(r)}><Trash2/></button></nav>
   </section>)}</div>
   {data.total>12&&<nav className="pager"><button disabled={!offset} onClick={()=>page(offset-12)}>Previous</button>
    Page {offset/12+1} of {Math.ceil(data.total/12)}<button disabled={offset+12>=data.total} onClick={()=>page(offset+12)}>Next</button></nav>}
  </>}
  {modal?.type==='edit'&&<OfferEditor {...{api,close,done}} record={modal.record} currency={me.currency}/>}
  {modal?.type==='weights'&&<Weights {...{api,close,done}} weights={data.weights}/>}
  {modal?.type==='comparison'&&<Comparison data={modal.data} close={close}/>}
 </div>
}
