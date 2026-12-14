export function localTime(instant,timeZone){
 const parts=new Intl.DateTimeFormat('en-GB',{timeZone,year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hourCycle:'h23'}).formatToParts(new Date(instant))
 const value=Object.fromEntries(parts.map(p=>[p.type,p.value]))
 return value.year+'-'+value.month+'-'+value.day+'T'+value.hour+':'+value.minute
}
export function monthDays(month){
 const start=new Date(month+'-01T00:00Z')
 const count=new Date(Date.UTC(start.getUTCFullYear(),start.getUTCMonth()+1,0)).getUTCDate()
 return [...Array((start.getUTCDay()+6)%7).fill(null),...Array.from({length:count},(_,i)=>month+'-'+String(i+1).padStart(2,'0'))]
}
export function shiftMonth(month,n){
 const d=new Date(month+'-01T00:00Z')
 d.setUTCMonth(d.getUTCMonth()+n)
 return d.toISOString().slice(0,7)
}
export function countdown(instant,now){
 const minutes=Math.ceil((Date.parse(instant)-now)/60000)
 if(minutes<=0)return 'Start time reached'
 const days=Math.floor(minutes/1440),hours=Math.floor(minutes%1440/60)
 return 'In '+[days&&days+'d',hours&&hours+'h',minutes%60&&minutes%60+'m'].filter(Boolean).join(' ')
}
export function calendarUrl(row){
 const format=t=>new Date(t).toISOString().replace(/[-:]/g,'').slice(0,15)+'Z'
 const start=Date.parse(row.startsAt)
 const params=new URLSearchParams({action:'TEMPLATE',text:(row.customTitle||row.kind)+' · '+row.company+' · '+row.title,
  dates:format(start)+'/'+format(start+row.duration*60000),location:row.venue||'',details:row.meetingUrl||''})
 return 'https://calendar.google.com/calendar/render?'+params
}
