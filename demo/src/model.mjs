export const statuses='Saved|Applied|Under Review|Shortlisted|Assessment|Interview|HR Discussion|Offer Received|Offer Accepted|Joined|Rejected|Withdrawn|On Hold|Offer Declined|No Response'.split('|')
export function date(delta=0){
 const now=new Date();now.setDate(now.getDate()+delta);return [now.getFullYear(),String(now.getMonth()+1).padStart(2,'0'),String(now.getDate()).padStart(2,'0')].join('-')
}
export const start=()=>date(-((new Date().getDay()+6)%7))
export function seed(){
 const names=['Orbit','Layers','Prism','Forma','Nova','Cedar','Flux','Pine']
 const roles=['Frontend Developer','Product Designer','Software Engineer','Full Stack Developer','UI Designer','Backend Engineer','Data Analyst','Java Developer']
 return Array.from({length:48},(_,i)=>{
 let status=['Interview','Applied','Shortlisted','Offer Received','Under Review','Applied','Interview'][i]|| (i==9?'Offer Received':i<25?'Applied':i<29?'Interview':'Rejected')
 let day=i<7?date(-Math.min(i,(new Date().getDay()+6)%7)):i<24?date(-[1,2,2,2,2,2,3,3,4,4,4,5,5,5,5,6,6][i-7]):date(-7-Math.floor((i-24)*20/24))
 return {id:String(i),company:names[i%8]+['',' Labs',' Systems',' Studio',' Cloud',' Digital'][Math.floor(i/8)],role:roles[i%8],status,day,location:['Bengaluru','Remote','Hyderabad','Pune'][i%4],notes:'',history:[...(i%3===0?[day+" · Interview"]:[]),day+" · "+status],interview:status==='Interview'?date([0,6].includes(i)?(i?3:1):i-22):'',time:i?'14:00':'10:30',type:i?'HR interview':'Technical interview'}
 })
}
export const weekly=rows=>rows.filter(r=>r.day&&r.day>=start()&&r.day<=date()&&r.status!=='Saved').length
export function metrics(rows){
 const sent=rows.filter(r=>r.day&&r.status!=='Saved'), offers=sent.filter(r=>['Offer Received','Offer Accepted','Joined','Offer Declined'].includes(r.status)||r.history.some(h=>h.includes('Offer Received'))), meetings=sent.filter(r=>r.interview>=date()&&r.status==='Interview')
 return [sent.length,sent.filter(r=>!['Rejected','Withdrawn','Joined','Offer Declined','No Response'].includes(r.status)).length,meetings.length,offers.length]
}
