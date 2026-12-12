import React,{useState,useEffect} from 'react'
import {Camera,Check,MapPin,Target,UserRound} from 'lucide-react'

const steps=['Your details','Experience & skills','Job preferences','Weekly goal']
const tags=['Java','Spring Boot','SQL','React','Python','JavaScript','AWS','Git']
const roles=['Backend Developer','Java Developer','Frontend Developer','Full Stack Developer','Data Analyst']
const editable=['name','phone','location','education','qualifications','experience','employmentStatus','skills','preferredRole','preferredLocations','expectedSalary','github','linkedin','portfolio','currency','timezone','theme','weeklyGoal','photo']

async function avatar(file){
 if(!['image/png','image/jpeg'].includes(file.type)||file.size>5000000)throw Error('Choose a PNG or JPEG up to 5 MB.')
 const bitmap=await createImageBitmap(file)
 const size=Math.min(bitmap.width,bitmap.height)
 const canvas=document.createElement('canvas')
 canvas.width=canvas.height=192
 canvas.getContext('2d').drawImage(bitmap,(bitmap.width-size)/2,(bitmap.height-size)/2,size,size,0,0,192,192)
 bitmap.close()
 return canvas.toDataURL('image/png')
}

export default function Profile({me,save,back}){
 const [form,update]=useState(()=>Object.fromEntries(editable.map(k=>[k,me[k]??''])))
 const [step,move]=useState(0),[busy,wait]=useState(false),[error,warn]=useState(''),[sample,seed]=useState(false)
 const fresh=!me.onboarded
 function set(k,value){update(old=>({...old,[k]:value}))}
 useEffect(()=>{document.documentElement.dataset.theme=form.theme||'system'
   return ()=>{document.documentElement.dataset.theme=me.theme||'system'}
 },[form.theme,me.theme])
 const bind=k=>({name:k,value:form[k],onChange:e=>set(k,e.target.value)})
 const field=(k,label,props={})=><label>{label}<input {...bind(k)} {...props}/></label>
 const area=(k,label,max)=><label>{label}<textarea rows="3" maxLength={max} {...bind(k)}/></label>
 function choices(k,items){
  const values=form[k].split(',').map(v=>v.trim()).filter(Boolean)
  return <div className="choices">{items.map(item=>{
   const selected=values.some(v=>v.toLowerCase()===item.toLowerCase())
   return <button type="button" key={item} aria-pressed={selected}
    onClick={()=>set(k,(selected?values.filter(v=>v.toLowerCase()!==item.toLowerCase()):[...values,item]).join(', '))}>
    {selected&&<Check size={14}/>} {item}</button>
  })}</div>
 }
 function next(n){warn('');move(n);window.scrollTo(0,0)}
 async function submit(event){
  event.preventDefault()
  if(busy)return
  if(!form.name.trim()){warn('Enter your name.');return}
  if((!fresh||step>=2)&&!form.preferredRole.trim()){warn('Enter a preferred role.');return}
  if(fresh&&step<3){next(step+1);return}
  wait(true);warn('')
  try{await save({...form,theme:form.theme||'system',weeklyGoal:Number(form.weeklyGoal),
    expectedSalary:form.expectedSalary===''?null:form.expectedSalary,photo:form.photo||null},sample)}
  catch(e){warn(e.message);wait(false)}
 }
 const show=n=>!fresh||step===n
 return <div className="profile">
  {fresh?<><p className="eyebrow">Step {step+1} of 4</p><h1>{step===0?'Welcome to CareerFlow':steps[step]}</h1>
    <progress value={step+1} max={4} aria-label="Setup progress"/>
    <p>{['Start with your name and location. You can edit these details later.','Choose a few skills or enter your own, separated by commas.','Add your preferred roles and locations to shape your search.','Choose a realistic target for applications each week.'][step]}</p></>:<h1>Edit profile</h1>}
  <form onSubmit={submit}>
   {show(0)&&<fieldset><legend><UserRound/>Personal information</legend>
    <div className="portrait">{form.photo?<img src={form.photo} alt="Profile preview"/>:<span>{form.name.trim()[0]?.toUpperCase()||'?'}</span>}
     <label><Camera size={16}/>Profile photo<input type="file" accept="image/png,image/jpeg" onChange={async e=>{
      const file=e.target.files[0];if(!file)return
      wait(true);warn('')
      try{set('photo',await avatar(file))}catch{warn('Choose a readable PNG or JPEG up to 5 MB.')}finally{wait(false)}
     }}/></label>
     {form.photo&&<button type="button" className="secondary" onClick={()=>set('photo','')}>Remove photo</button>}</div>
    <div className="pair">{field('name','Name',{required:true,maxLength:80,autoComplete:'name'})}
     <label>Verified email<input type="email" readOnly value={me.email}/></label>
     {field('phone','Phone',{type:'tel',maxLength:32,autoComplete:'tel'})}
     {field('location','Current location',{placeholder:'Hyderabad, India',maxLength:160})}</div>
    {['github','linkedin','portfolio'].map((k,i)=><React.Fragment key={k}>{field(k,['GitHub URL','LinkedIn URL','Portfolio URL'][i],{type:'url',placeholder:'https://',maxLength:500,pattern:'https://.+'})}</React.Fragment>)}
   </fieldset>}
   {show(1)&&<fieldset><legend>Experience and skills</legend>
    {field('skills','Skills',{maxLength:800})}{choices('skills',tags)}
    {field('employmentStatus','Employment status',{placeholder:'Student, employed, seeking work…',maxLength:80})}
    {area('education','Education',1500)}{area('qualifications','Qualifications and certifications',1500)}
    {area('experience','Work experience',3000)}
   </fieldset>}
   {show(2)&&<fieldset><legend><MapPin/>Job preferences</legend>
    {field('preferredRole','Preferred roles',{required:true,maxLength:120})}{choices('preferredRole',roles)}
    {field('preferredLocations','Preferred locations',{maxLength:600,placeholder:'Hyderabad, Bengaluru, Remote'})}
    <div className="pair">{field('expectedSalary','Expected annual salary',{type:'number',min:0,max:'9999999999999.99',step:'0.01',placeholder:'600000'})}
    <label>Currency<select {...bind('currency')}>{['INR','USD','EUR','GBP'].map(c=><option key={c}>{c}</option>)}</select></label></div>
   </fieldset>}
   {show(3)&&<fieldset><legend><Target/>Goals and display</legend>
    {field('weeklyGoal','Applications per week',{type:'number',required:true,min:1,max:2147483647})}
    {field('timezone','Time zone',{required:true,list:'zones',maxLength:64})}
    <datalist id="zones">{[...new Set(['Asia/Kolkata','UTC',...(Intl.supportedValuesOf?.('timeZone')||[])])].map(t=><option value={t} key={t}/>)}</datalist>
    <label>Theme<select {...bind('theme')}><option value="system">Use device setting</option><option value="light">Light</option><option value="dark">Dark</option></select></label>
    {fresh&&<label className="check"><input type="checkbox" checked={sample} onChange={e=>seed(e.target.checked)}/>Add three removable fictional applications</label>}
   </fieldset>}
   {error&&<p role="alert">{error}</p>}
   <nav>{(!fresh||step>0)&&<button type="button" className="secondary" disabled={busy} onClick={()=>fresh?next(step-1):back()}>{fresh?'Back':'Cancel'}</button>}
    <button disabled={busy}>{busy?'Working…':fresh&&step<3?'Continue':'Save profile'}</button></nav>
  </form>
 </div>
}
