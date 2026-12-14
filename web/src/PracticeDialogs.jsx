import React,{useState} from 'react'
import {CheckCircle2,ChevronLeft,ChevronRight,RotateCcw} from 'lucide-react'
import {Dialog} from './ApplicationEditor'

export function PracticeCard({api,item,close,done}){
 const [answer,set]=useState(item.answer||''),[state,rate]=useState(item.state==='Ready'?'Ready':'Review')
 const [busy,wait]=useState(false),[error,warn]=useState('')
 function cancel(){
  if(!busy&&(answer===(item.answer||'')||confirm('Discard your unsaved answer?')))close()
 }
 async function save(remove=false){
  if(busy||remove&&!confirm('Permanently clear your answer and self-review for this question?'))return
  wait(true);warn('')
  try{
   await api('/prep/questions/'+item.id,remove?'DELETE':'PUT',remove?undefined:{answer:answer.trim(),state})
   done(remove?'Practice reset.':'Answer and self-review saved.')
  }catch(e){warn(e.message)}finally{wait(false)}
 }
 return <Dialog title={item.topic+' practice'} close={cancel}>
  <form onSubmit={e=>{e.preventDefault();save()}}>
   <div><span className="eyebrow">{item.category} · {item.difficulty}</span><h2>{item.prompt}</h2></div>
   <label>Your answer<textarea required maxLength={5000} rows={6} value={answer} onChange={e=>set(e.target.value)}
    placeholder={item.category==='HR'?'Use a real example. What did you do and what happened?':'Explain the idea in your own words and include an example.'}/></label>
   <details className="hints"><summary>Review guidance</summary><p>{item.guidance}</p></details>
   <fieldset><legend>Self-review</legend><div className="choices">
    {['Review','Ready'].map(v=><button key={v} type="button" aria-pressed={state===v} onClick={()=>rate(v)}>{v==='Review'?'Practice again':'Ready'}</button>)}</div>
    <small>Self-reviews are private and do not change your aptitude score.</small>
   </fieldset>
   <div className="dialog-actions">{error&&<p role="alert">{error}</p>}<nav>
    {item.state!=='New'&&<button type="button" className="secondary" disabled={busy} onClick={()=>save(true)}>Reset practice</button>}
    <button type="button" className="secondary" disabled={busy} onClick={cancel}>Cancel</button>
    <button disabled={busy||!answer.trim()}>{busy?'Saving…':'Save answer'}</button>
   </nav></div>
  </form>
 </Dialog>
}

export function Aptitude({test,items,api,close,finished}){
 const [answers,choose]=useState({}),[index,step]=useState(0),[key]=useState(()=>crypto.randomUUID())
 const [busy,wait]=useState(false),[error,warn]=useState('')
 const item=items[index],last=index===items.length-1,count=Object.keys(answers).length
 function cancel(){
  if(!busy&&(!count||confirm('Leave this test? Unsubmitted answers will be lost.')))close()
 }
 async function submit(){
  if(busy||count!==items.length)return
  wait(true);warn('')
  try{
   const result=await api('/prep/tests/'+test.id+'/submit','POST',{answers},null,{'Idempotency-Key':key})
   finished(result)
  }catch(e){warn(e.status===409?'This attempt already has a result. Open Results to review it.':e.message)}
  finally{wait(false)}
 }
 return <Dialog title={test.title} close={cancel}>
  <div className="quiz-pad">
   <div className="spread"><strong aria-live="polite">Question {index+1} of {items.length}</strong><small>{count} answered</small></div>
   <progress value={count} max={items.length} aria-label="Answered questions"/>
   <fieldset key={item.number}><legend>{item.prompt}</legend>
    {item.choices.map((text,i)=><label key={i} className="quiz-choice">
     <input type="radio" disabled={busy} name="choice" checked={answers[item.number]===i} onChange={()=>choose({...answers,[item.number]:i})}/>{text}
    </label>)}
   </fieldset>
   {error&&<p role="alert">{error}</p>}
   <nav><button className="secondary" disabled={!index||busy} onClick={()=>step(index-1)}><ChevronLeft/>Previous</button>
    {last?<button disabled={count!==items.length||busy} onClick={submit}>{busy?'Scoring…':'Submit test'}</button>:
     <button disabled={answers[item.number]==null} onClick={()=>step(index+1)}>Next question<ChevronRight/></button>}</nav>
  </div>
 </Dialog>
}

export function Result({result,close,retake,busy,error,zone}){
 const [mistakes,filter]=useState(false)
 return <Dialog title="Test results" close={close}>
  <div className="quiz-pad">
   <div className="result-banner"><strong>{result.score}%</strong><h2>{result.title}</h2>
    <span>{result.earned} of {result.possible} correct</span>
    <small>{new Date(result.submittedAt).toLocaleString(undefined,{timeZone:zone})}</small>
   </div>
   <div className="spread"><label className="check"><input type="checkbox" checked={mistakes} onChange={e=>filter(e.target.checked)}/>Only missed questions</label>
    <button className="secondary" disabled={busy} onClick={()=>retake({id:result.testId,title:result.title})}><RotateCcw/>Retake</button></div>
   {error&&<p role="alert">{error}</p>}
   {mistakes&&result.earned===result.possible&&<p>All answers were correct.</p>}
   {result.items.map(item=>{
    const chosen=result.answers[item.number],correct=chosen===item.solution
    if(correct&&mistakes)return null
    return <article key={item.number} className="answer-review">
     <span className={'pill '+(correct?'green':'red')}>{correct?'Correct':'Incorrect'}</span>
     <h2>{item.number}. {item.prompt}</h2>
     <p>Your answer · {item.choices[chosen]}</p>
     {!correct&&<strong>Correct answer · {item.choices[item.solution]}</strong>}
     <p>{item.explanation}</p>
    </article>
   })}
   <button onClick={close}><CheckCircle2/>Done</button>
  </div>
 </Dialog>
}
