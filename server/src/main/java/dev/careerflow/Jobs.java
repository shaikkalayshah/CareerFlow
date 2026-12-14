package dev.careerflow;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/jobs")
class Jobs {
 private final Applications apps;
 private final JobFeed feed;
 private final JdbcTemplate db;
 private final int cap;
 Jobs(Applications apps,JobFeed feed,JdbcTemplate db,@Value("${SAVED_JOB_LIMIT:500}") int cap){
  this.apps=apps;this.feed=feed;this.db=db;this.cap=Math.clamp(cap,1,500);
 }
 record Preferences(@NotNull @Pattern(regexp="|Entry-Level|Junior|Mid-Level|Senior|Lead|Manager|Director|Executive") String level,
   boolean alerts,@Min(0) @Max(100) int threshold){}
 record Context(UUID id,LocalDate today,JobMatch.Profile profile,Preferences preferences,LocalDate dismissed){}
 private Context context(Principal p){
  var owner=apps.owner(p,false);
  return db.queryForObject("""
   select skills,preferred_role,preferred_locations,expected_salary,currency,coalesce(j.experience_level,'') as lvl,
   coalesce(j.alerts,false) as alerts,coalesce(j.threshold,60) as threshold,j.dismissed_on
   from profiles p left join job_preferences j on j.user_id=p.user_id where p.user_id=?
   """,(r,n)->new Context(owner.id(),owner.today(),new JobMatch.Profile(r.getString("skills"),r.getString("lvl"),r.getString("preferred_role"),
    r.getString("preferred_locations"),r.getBigDecimal("expected_salary"),r.getString("currency")),
    new Preferences(r.getString("lvl"),r.getBoolean("alerts"),r.getInt("threshold")),r.getObject("dismissed_on",LocalDate.class)),owner.id());
 }
 private static final String ACTIVE="j.hidden=false and j.valid_until>current_timestamp and (j.expires_at is null or j.expires_at>current_timestamp)";
 private static String clean(String s){return Objects.toString(s,"").strip().toLowerCase(Locale.ROOT);}
 private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST);}
 private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
 record Filters(String q,String location,String type,String level,BigDecimal minSalary){}
 private static final Filters ALL=new Filters(null,null,null,null,null);
 private List<Map<String,Object>> results(Context c,String view,Filters f,String id){
  var args=new ArrayList<Object>();args.add(c.id);args.add(c.id);args.add(feed.source());
  String sql="""
   select j.id,j.source,j.company,j.title,j.location,j.employment_type as "type",j.experience_level as "level",
   j.skills,j.url,j.salary_min as "salaryMin",j.salary_max as "salaryMax",j.currency,
   j.published_at as "publishedAt",j.expires_at as "expiresAt",
   case when s.user_id is null then false else true end as saved,
   case when r.user_id is null then false else true end as reported,
   """+"case when "+ACTIVE+" then true else false end as available"+(id!=null?",j.description":"")+"""
    from job_listings j left join saved_jobs s on s.job_id=j.id and s.user_id=?
    left join job_reports r on r.job_id=j.id and r.user_id=? where j.source=?
   """;
  if(id!=null){sql+=" and j.hidden=false and j.id=?";args.add(id);}
  else if(view.equals("saved"))sql+=" and j.hidden=false and s.user_id is not null";
  else sql+=" and "+ACTIVE+(view.equals("recommended")?" and r.user_id is null":"");
  if(f.minSalary!=null){
   if(f.minSalary.signum()<0||f.minSalary.precision()>15||f.minSalary.scale()<-13)throw bad();
   sql+=" and j.currency=? and j.salary_max>=?";args.add(c.profile.currency());args.add(f.minSalary);
  }
  for(String v:List.of(clean(f.q),clean(f.location),clean(f.type),clean(f.level)))if(v.length()>200)throw bad();
  var rows=db.queryForList(sql+" order by "+(view.equals("saved")?"s.saved_at":"j.published_at")+" desc,j.id",args.toArray());
  rows.removeIf(r->!clean(r.get("title")+" "+r.get("company")+" "+r.get("skills")).contains(clean(f.q))
    ||!clean((String)r.get("location")).contains(clean(f.location))
    ||!clean((String)r.get("level")).contains(clean(f.level))||!clean((String)r.get("type")).contains(clean(f.type)));
  for(var row:rows){
   if(!Boolean.TRUE.equals(row.get("available")))row.put("url",null);
   row.put("match",JobMatch.score(c.profile,(String)row.get("skills"),(String)row.get("level"),(String)row.get("title"),
    (String)row.get("location"),(BigDecimal)row.get("salaryMax"),(String)row.get("currency")));
  }
  if(view.equals("recommended")){
   rows.removeIf(r->score(r)<=0);
   rows.sort(Comparator.comparingInt(Jobs::score).reversed());
  }
  return rows;
 }
 private static int score(Map<String,Object> row){return Objects.requireNonNullElse(((JobMatch.Score)row.get("match")).score(),0);}
 private int saved(UUID id){return db.queryForObject("select count(*) from saved_jobs where user_id=?",Integer.class,id);}
 @GetMapping
 Map<String,Object> list(Principal p,@ModelAttribute Filters filters,@RequestParam(defaultValue="explore") String view,
    @RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="12") int limit){
  if(!Set.of("explore","saved","recommended").contains(view)||offset<0||limit<1||limit>50)throw bad();
  var c=context(p);
  var rows=results(c,view,filters,null);
  var output=new LinkedHashMap<String,Object>();
  output.put("items",rows.stream().skip(offset).limit(limit).toList());output.put("total",rows.size());
  output.put("savedCount",saved(c.id));output.put("limitSaved",Operations.cap(db,"bookmarks",cap));output.put("preferences",c.preferences);
  output.put("source",feed.source());output.put("feedState",feed.state);output.put("lastSync",feed.lastSync);
  return output;
 }
 @GetMapping("/{id}")
 Map<String,Object> detail(Principal p,@PathVariable String id){
  return results(context(p),"explore",ALL,id).stream().findFirst().orElseThrow(Jobs::missing);
 }
 @PutMapping("/{id}/saved") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void save(Principal p,@PathVariable String id){
  var u=apps.owner(p,true).id();
  if(db.queryForObject("select count(*) from saved_jobs where user_id=? and job_id=?",Integer.class,u,id)>0)return;
  if(saved(u)>=Operations.cap(db,"bookmarks",cap))throw new ResponseStatusException(HttpStatus.INSUFFICIENT_STORAGE);
  if(db.update("insert into saved_jobs(user_id,job_id) select ?,j.id from job_listings j where j.id=? and j.source=? and "+ACTIVE,u,id,feed.source())!=1)throw missing();
 }
 @DeleteMapping("/{id}/saved") @ResponseStatus(HttpStatus.NO_CONTENT)
 void remove(Principal p,@PathVariable String id){
  db.update("delete from saved_jobs where user_id=? and job_id=?",apps.owner(p,false).id(),id);
 }
 record Report(@NotNull @Pattern(regexp="Payment requested|Misleading details|Suspicious link|Closed position|Other") String category){}
 @PostMapping("/{id}/report") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void report(Principal p,@PathVariable String id,@Valid @RequestBody Report body){
  var u=apps.owner(p,true).id();
  if(db.queryForObject("select count(*) from job_reports where user_id=? and job_id=?",Integer.class,u,id)>0)return;
  if(db.update("insert into job_reports(user_id,job_id,category) select ?,id,? from job_listings where id=? and source=?",u,body.category,id,feed.source())!=1)throw missing();
 }
 @PutMapping("/preferences") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void preferences(Principal p,@Valid @RequestBody Preferences v){
  var id=apps.owner(p,true).id();
  if(db.update("update job_preferences set experience_level=?,alerts=?,threshold=? where user_id=?",v.level,v.alerts,v.threshold,id)==0)
   db.update("insert into job_preferences(experience_level,alerts,threshold,user_id) values(?,?,?,?)",v.level,v.alerts,v.threshold,id);
 }
 @GetMapping("/daily")
 Map<String,Object> daily(Principal p){
  var c=context(p);
  var rows=results(c,"recommended",ALL,null);
  long count=c.preferences.alerts&&!c.today.equals(c.dismissed)?rows.stream().filter(r->score(r)>=c.preferences.threshold).count():0;
  return Map.of("items",rows.stream().limit(3).toList(),"count",count,"date",c.today);
 }
 @PostMapping("/daily/read") @ResponseStatus(HttpStatus.NO_CONTENT)
 void dismiss(Principal p){
  var u=apps.owner(p,false);
  db.update("update job_preferences set dismissed_on=? where user_id=?",u.today(),u.id());
 }
}
