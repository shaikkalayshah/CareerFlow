package dev.careerflow;

import java.security.Principal;
import java.time.*;
import java.time.temporal.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/analytics")
class Analytics {
 private final Applications apps;
 private final JdbcTemplate db;
 Analytics(Applications apps,JdbcTemplate db){this.apps=apps;this.db=db;}

 private record Outcome(int active,int shortlisted,int interviewed,int offers,int selected,int rejected,Long days){}
 private static Double rate(long n,long d){return d==0?null:Math.round(1000d*n/d)/10d;}
 private static class Stats {
  long submitted,active,shortlisted,interviewed,offers,selected,rejected,responses,days;
  void add(Outcome o){
   submitted++;active+=o.active;shortlisted+=o.shortlisted;interviewed+=o.interviewed;
   offers+=o.offers;selected+=o.selected;rejected+=o.rejected;
   if(o.days!=null){days+=o.days;responses++;}
  }
  Map<String,Object> report(String label){
   var r=new LinkedHashMap<String,Object>();
   r.put("label",label);r.put("submitted",submitted);r.put("active",active);r.put("shortlisted",shortlisted);
   r.put("interviewed",interviewed);r.put("offers",offers);r.put("selected",selected);r.put("rejected",rejected);
   r.put("success",rate(offers,submitted));r.put("interviewRate",rate(interviewed,submitted));r.put("offerRate",rate(offers,interviewed));
   r.put("responses",responses);r.put("responseDays",responses==0?null:Math.round(10d*days/responses)/10d);
   return r;
  }
 }
 private static class Groups extends TreeMap<String,Stats>{
  Groups(){super(String.CASE_INSENSITIVE_ORDER);}
  void add(String name,Outcome outcome){computeIfAbsent(Objects.toString(name,"Unspecified"),k->new Stats()).add(outcome);}
  List<Map<String,Object>> report(boolean dates){
   var entries=new ArrayList<>(entrySet());
   if(dates)Collections.reverse(entries);
   else entries.sort(Comparator.<Map.Entry<String,Stats>>comparingLong(e->e.getValue().offers).reversed()
    .thenComparing(Comparator.comparingLong((Map.Entry<String,Stats> e)->e.getValue().submitted).reversed()));
   return entries.stream().map(e->e.getValue().report(e.getKey())).toList();
  }
 }
 @GetMapping
 Map<String,Object> summary(Principal p,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to){
  if(from!=null&&to!=null&&from.isAfter(to))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var owner=apps.owner(p,false);
  var current=owner.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  var args=new ArrayList<Object>();args.add(owner.id());
  String sql="select * from application_outcomes where user_id=?";
  if(from!=null){sql+=" and submitted_on>=?";args.add(from);}
  if(to!=null){sql+=" and submitted_on<=?";args.add(to);}
  var total=new Stats();
  var companies=new Groups();var sources=new Groups();var resumes=new Groups();
  var weeks=new Groups();var months=new Groups();
  var skills=new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
  db.query(sql,(RowCallbackHandler)r->{
   LocalDate date=r.getObject("submitted_on",LocalDate.class),response=r.getObject("first_response_on",LocalDate.class);
   var outcome=new Outcome(r.getInt("active"),r.getInt("shortlisted"),r.getInt("interviewed"),r.getInt("offered"),
     r.getInt("selected"),r.getInt("rejected"),response==null?null:ChronoUnit.DAYS.between(date,response));
   total.add(outcome);
   companies.add(r.getString("company"),outcome);
   sources.add(r.getString("application_source"),outcome);
   resumes.add(r.getString("resume_version"),outcome);
   weeks.add(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString(),outcome);
   months.add(YearMonth.from(date).toString(),outcome);
   var seen=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
   for(String term:Objects.toString(r.getString("required_skills"),"").split("[,;\\r\\n]")){
    if(!term.isBlank()&&seen.add(term.strip()))skills.merge(term.strip(),1,Integer::sum);
   }
  },args.toArray());
  int count=db.queryForObject("select count(*) from applications where user_id=? and sample=false and deleted_at is null and submitted_on between ? and ?",
    Integer.class,owner.id(),current,owner.today());
  int goal=db.queryForObject("select weekly_goal from profiles where user_id=?",Integer.class,owner.id());
  var result=new LinkedHashMap<String,Object>();
  result.put("total",total.report("All submissions"));result.put("companies",companies.report(false));
  result.put("sources",sources.report(false));result.put("resumes",resumes.report(false));
  result.put("weeks",weeks.report(true));result.put("months",months.report(true));
  result.put("skills",skills.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed())
    .map(e->Map.of("skill",e.getKey(),"count",e.getValue(),"share",rate(e.getValue(),total.submitted))).toList());
  result.put("weekly",count);result.put("goal",goal);result.put("progress",rate(count,goal));result.put("today",owner.today());
  return result;
 }
}
