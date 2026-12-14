package dev.careerflow;

import java.security.Principal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
class Dashboard {
 private final JdbcTemplate db;
 private final Applications applications;
 Dashboard(JdbcTemplate db,Applications applications){this.db=db;this.applications=applications;}

 private static Double percent(long n,long d){return d==0?null:Math.round(1000.0*n/d)/10.0;}

 @GetMapping("/api/v1/dashboard")
 Map<String,Object> summary(Principal principal){
  var owner=applications.owner(principal,false);
  var id=owner.id();
  var today=owner.today();
  LocalDate monday=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  int goal=db.queryForObject("select weekly_goal from profiles where user_id=?",Integer.class,id);
  var totals=db.queryForMap("""
    select count(*) as submitted,
    count(case when a.status not in ('Saved','Joined','Rejected','Withdrawn','Offer Declined','No Response') then 1 end) as active,
    count(case when h.interviewed=1 or exists (
      select 1 from interviews i where i.user_id=a.user_id and i.application_id=a.id and i.state='Completed'
    ) then 1 end) as interviewed,
    count(case when h.offered=1 then 1 end) as offers,
    count(case when h.shortlisted=1 then 1 end) as shortlisted,
    count(case when a.status='Rejected' then 1 end) as rejected,
    count(case when h.selected=1 then 1 end) as selected,
    count(case when a.submitted_on between ? and ? then 1 end) as weekly
    from applications a left join (
      select application_id,
       max(case when status in ('Interview','HR Discussion') then 1 else 0 end) as interviewed,
       max(case when status in ('Offer Received','Offer Accepted','Joined','Offer Declined') then 1 else 0 end) as offered,
       max(case when status='Shortlisted' then 1 else 0 end) as shortlisted,
       max(case when status in ('Offer Accepted','Joined') then 1 else 0 end) as selected
      from application_history where user_id=? group by application_id
    ) h on a.id=h.application_id
    where a.user_id=? and a.sample=false and a.deleted_at is null and a.submitted_on is not null
    """,monday,today,id,id);
  var result=new LinkedHashMap<String,Object>();
  totals.forEach((k,v)->result.put(k.toLowerCase(Locale.ROOT),v));
  long submitted=((Number)result.get("submitted")).longValue();
  long offers=((Number)result.get("offers")).longValue();
  long interviewed=((Number)result.get("interviewed")).longValue();
  result.put("success",percent(offers,submitted));
  result.put("interviewRate",percent(interviewed,submitted));
  result.put("offerRate",percent(offers,interviewed));
  result.put("upcoming",db.queryForObject("""
    select count(*) from interviews i join applications a on a.user_id=i.user_id and a.id=i.application_id
    where i.user_id=? and a.deleted_at is null and a.sample=false and i.starts_at>=current_timestamp and i.state='Scheduled'
    """,Long.class,id));
  result.put("goal",goal);result.put("today",today);
  result.put("progress",percent(((Number)result.get("weekly")).longValue(),goal));
  result.put("statuses",db.queryForList("""
   select status,count(*) as total from applications where user_id=? and deleted_at is null and sample=false group by status order by total desc,status
   """,id));
  result.put("activity",db.queryForList("""
   select a.id,a.company,a.title,h.event,h.status,h.changed_at as "changedAt"
   from application_history h join applications a on h.application_id=a.id and h.user_id=a.user_id
   where h.user_id=? and a.sample=false and a.deleted_at is null order by h.changed_at desc,h.revision desc limit 5
   """,id));
  result.put("due",db.queryForList("""
   select * from (
     select id,company,title,deadline as due,'Deadline' as kind from applications
      where user_id=? and sample=false and deleted_at is null and deadline>=? and status not in ('Rejected','Joined','Withdrawn','Offer Declined')
     union all
     select id,company,title,follow_up as due,'Follow-up' as kind from applications
      where user_id=? and sample=false and deleted_at is null and follow_up is not null and status not in ('Rejected','Joined','Withdrawn','Offer Declined')
   ) dates order by due,id limit 6
   """,id,today,id));
  var counts=new HashMap<LocalDate,Integer>();
  db.query("""
   select submitted_on,count(*) from applications where user_id=? and sample=false and deleted_at is null
   and submitted_on between ? and ? group by submitted_on
   """,(org.springframework.jdbc.core.RowCallbackHandler)r->counts.put(r.getDate(1).toLocalDate(),r.getInt(2)),
   id,today.withDayOfMonth(1).minusMonths(5),today);
  result.put("daily",today.minusDays(6).datesUntil(today.plusDays(1)).map(d->Map.of("date",d,"total",counts.getOrDefault(d,0))).toList());
  var monthly=new ArrayList<Map<String,Object>>();
  for(int i=5;i>=0;i--){
   var month=today.withDayOfMonth(1).minusMonths(i);
   int n=month.datesUntil(month.plusMonths(1)).mapToInt(d->counts.getOrDefault(d,0)).sum();
   monthly.add(Map.of("date",month,"total",n));
  }
  result.put("monthly",monthly);
  return result;
 }
}
