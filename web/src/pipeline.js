export const statuses='Saved|Applied|Under Review|Shortlisted|Assessment|Interview|HR Discussion|Offer Received|Offer Accepted|Joined|Rejected|Withdrawn|On Hold|Offer Declined|No Response'.split('|')
export const priorities=['High','Medium','Low']
export const modes=['Remote','Hybrid','On-site']
export const currencies=['INR','USD','EUR','GBP']
export const groups=[
 ['Role and company',[
  ['companyName','Company name','text',160],['jobTitle','Job title','text',180],
  ['status','Status',statuses],['priority','Priority',priorities],
  ['reference','Job reference ID','text',120],['source','Application source','text',140],
  ['postingUrl','Job posting URL','url',2000],['companyWebsite','Company website','url',2000],
  ['location','Job location','text',160],['workMode','Work mode',modes],
  ['employmentType','Employment type','text',60],['experience','Experience required','text',200]
 ]],
 ['Dates and resume',[
  ['submittedOn','Application date','date'],['deadline','Application deadline','date'],
  ['followUp','Follow-up date','date'],['resumeVersion','Resume version label','text',120],['firstResponseOn','First employer response','date']
 ]],
 ['Salary and recruiter',[
  ['salaryMin','Minimum annual salary','number'],['salaryMax','Maximum annual salary','number'],
  ['currency','Salary currency',currencies],['rating','Company rating (1–5)','number'],
  ['recruiterName','Recruiter name','text',160],['recruiterEmail','Recruiter email','email',254],
  ['recruiterPhone','Recruiter phone','tel',40],['tags','Tags','text',500]
 ]],
 ['Requirements and notes',[
  ['requiredSkills','Required skills','textarea',1500],['description','Job description','textarea',30000],
  ['notes','Personal notes','textarea',5000]
 ]]
]
export const fields=groups.flatMap(([,items])=>items)
export const labels=Object.fromEntries(fields.map(([k,title])=>[k,title]))
export function payload(row){
 return Object.fromEntries(fields.map(([key])=>{
  let value=row[key]
  if(typeof value==='string')value=value.trim()
  if(value==null||value==='')value=null
  if(key==='rating'&&value!==null)value=Number(value)
  return [key,value]
 }))
}
export function day(date,options={day:'numeric',month:'short',year:'numeric'}){
 return date?new Date(date.slice(0,10)+'T12:00:00').toLocaleDateString('en-GB',options):'—'
}
export function tone(status){
 if(['Offer Accepted','Joined','Offer Received','Shortlisted'].includes(status))return 'green'
 if(['Interview','Assessment','HR Discussion'].includes(status))return 'violet'
 if(['Applied','Under Review'].includes(status))return 'blue'
 if(['Rejected','Offer Declined'].includes(status))return 'red'
 return 'neutral'
}
