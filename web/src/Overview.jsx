import React,{useState} from 'react'
import {BriefcaseBusiness,Activity,MessagesSquare,Gift,Target,Clock3,CalendarDays,ChevronRight,ChartNoAxesColumn,ChartPie} from 'lucide-react'
import {day,tone} from './pipeline'

export function Status({value}){
 return <span className={'pill '+tone(value)}>{value}</span>
}
function ActivityChart({data}){
 const [period,set]=useState('daily')
 const series=data[period], max=Math.max(1,...series.map(d=>d.total))
 return <section className="span2">
  <div className="spread"><h2><ChartNoAxesColumn/>Application activity</h2>
   <select value={period} aria-label="Activity period" onChange={e=>set(e.target.value)}>
    <option value="daily">Last 7 days</option><option value="monthly">Last 6 months</option>
   </select></div>
  <p>Submitted applications</p>
  <div className="bars">{series.map(({date,total})=><div key={date} className="bar-slot">
   <div className="bar" style={{height:total?Math.max(4,total/max*85)+'%':'2px',opacity:total?1:.45}}>
    <strong>{total}</strong>
   </div>
   <time dateTime={date}>{day(date,period==='daily'?{weekday:'short'}:{month:'short'})}</time>
  </div>)}</div>
 </section>
}
function Goal({data,edit}){
 return <section className="goal">
  <div className="spread"><h2><Target/>Weekly goal</h2><button onClick={edit}>Edit goal</button></div>
  <div className="score">{data.weekly}<small> / {data.goal} applications</small></div>
  <progress aria-label="Weekly goal" value={data.weekly} max={data.goal}/>
  <div>{data.weekly>=data.goal?'Goal reached this week':(data.goal-data.weekly)+' more to reach your goal'}</div>
  <svg viewBox="0 0 410 108" aria-hidden="true" preserveAspectRatio="none">
   <circle fill="#f8e093" cx="323" cy="49" r="29"/>
   <path fill="#9dddc9" d="M0 66Q90 0 200 60T410 43V108H0"/>
   <path fill="#56b39a" d="M0 91Q90 45 167 70Q272 80 341 30Q358 17 410 52V108H0"/>
   <path fill="#128569" d="M0 63Q69 74 139 90T266 76Q346 38 410 79V108H0"/>
   <path fill="#096453" d="M0 84Q99 119 235 93L410 57V108H0"/>
   <path d="M100 108Q151 82 221 88T274 69T346 29" stroke="white" strokeWidth="2" fill="none" strokeDasharray="5 4"/>
   <path d="M346 30V4" stroke="#064937" strokeWidth="2"/><path d="M347 4q12 -6 25 2v13q-10 -6 -25 -2" fill="#007957"/>
  </svg>
 </section>
}
export default function Overview({data,me,go,open,profile,analytics}){
 const counts=[['Submitted',data.submitted,BriefcaseBusiness],['Active',data.active,Activity],['Reached interview',data.interviewed,MessagesSquare],['Offers received',data.offers,Gift]]
 const rates=[['Application success',data.success],['Interview conversion',data.interviewRate],['Offer conversion',data.offerRate]]
 return <>
  <div className="stats">{counts.map(([title,n,Icon])=><section key={title}><div><span><Icon/></span>{title}</div><strong>{n}</strong></section>)}</div>
  <div className="bento">
   <ActivityChart data={data}/><Goal data={data} edit={profile}/>
   <section className="span2"><div className="spread"><h2><Clock3/>Recent activity</h2><button className="text-link" onClick={()=>go('list')}>View all<ChevronRight/></button></div>
    {!data.activity.length&&<p>Add an application to start tracking changes here.</p>}
    {data.activity.map((r,i)=><button className="feed" key={r.id+i} onClick={()=>open(r.id)}>
     <span className="monogram">{r.company[0]}</span><span className="grow"><b>{r.title}</b><small>{r.company} · {r.event.toLowerCase()} · {new Date(r.changedAt).toLocaleDateString('en-GB',{day:'numeric',month:'short',timeZone:me.timezone})}</small></span>
     <Status value={r.status}/></button>)}
   </section>
   <section><h2><CalendarDays/>Deadlines & follow-ups</h2>
    {!data.due.length&&<p>Add a deadline or follow-up date to see it here.</p>}
    {data.due.map(r=><button key={r.id+r.kind} className="feed" onClick={()=>open(r.id)}>
     <span className="date-tile">{day(r.due,{month:'short'})}<b>{r.due.slice(-2)}</b></span>
     <span className="grow"><b>{r.company}</b><small>{r.kind} · {r.title}</small></span>
     {r.due<data.today&&<small className="late">Overdue</small>}</button>)}
   </section>
   <section><h2><ChartPie/>Current status</h2>
    {!data.statuses.length&&<p>No applications yet.</p>}
    {data.statuses.map(r=><button key={r.status} className="feed" onClick={()=>go('list',r.status)}><Status value={r.status}/><b>{r.total}</b></button>)}
   </section>
   <section className="span2"><div className="spread"><h2>Application outcomes</h2><button className="text-link" onClick={analytics}>Detailed analytics<ChevronRight/></button></div>
    <div className="outcomes">{rates.map(([title,n])=><div key={title}><small>{title}</small><b>{n==null?'—':n+'%'}</b></div>)}</div>
    <div className="outcomes">{[['Shortlisted',data.shortlisted],['Selected',data.selected],['Rejected',data.rejected]].map(([title,n])=><div key={title}><small>{title}</small><b>{n}</b></div>)}</div>
    <p>Each application counts once per milestone. A dash means no qualifying applications. Sample and recycled records are excluded.</p>
    <button className="text-link" onClick={()=>go('board')}>Open board <ChevronRight/></button>
   </section>
  </div>
 </>
}
