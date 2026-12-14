package dev.careerflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/interviews")
class Interviews {
 private final JdbcTemplate db;
 private final Applications applications;
 Interviews(JdbcTemplate db,Applications applications){this.db=db;this.applications=applications;}

 record Round(@NotNull UUID applicationId,@NotBlank String kind,@Size(max=120) String customTitle,
   @NotNull LocalDateTime startsAt,@NotBlank String zone,@Min(1) @Max(1440) int duration,
   @NotNull @Pattern(regexp="Scheduled|Completed|Cancelled") String state,
   @Size(max=2000) String meetingUrl,@Size(max=300) String venue,@Size(max=120) String result,
   @Size(max=5000) String feedback,@Size(max=5000) String notes,
   @Size(max=5) List<@NotNull @Min(1) @Max(10080) Integer> leads){}
 private static final Set<String> TYPES=Set.of("Aptitude test","Coding assessment","Online assessment",
   "Technical interview","HR interview","Managerial interview","Group discussion","System design interview",
   "Recorded video interview","Final interview","Custom");
 private static final String JOIN="""
    from interviews i join applications a on a.user_id=i.user_id and a.id=i.application_id
    """;
 private static final String SELECT="""
   select i.id,i.application_id as "applicationId",a.company,a.title,i.kind,i.custom_title as "customTitle",
   i.starts_at as "startsAt",i.duration,i.state,i.meeting_url as "meetingUrl",i.venue,i.result,i.feedback,i.notes,
   i.revision,i.modified_at as "modifiedAt",a.sample
   """+JOIN+" where i.user_id=? and a.deleted_at is null ";
 private ZoneId zone(UUID owner){
  return ZoneId.of(db.queryForObject("select timezone from profiles where user_id=?",String.class,owner));
 }
 private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST);}
 private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
 private static boolean validUrl(String s){
  if(s==null||s.isBlank())return true;
  try{
   URI url=URI.create(s);
   return "https".equalsIgnoreCase(url.getScheme())&&url.getHost()!=null&&url.getUserInfo()==null;
  }catch(IllegalArgumentException e){return false;}
 }
 @GetMapping
 List<Map<String,Object>> list(Principal p,@RequestParam(required=false) String month,
   @RequestParam(required=false) UUID applicationId,@RequestParam(defaultValue="false") boolean personal){
  UUID u=applications.owner(p,false).id();
  if(applicationId!=null)return db.queryForList(SELECT+"and i.application_id=? order by i.starts_at,i.id",u,applicationId);
  if(month==null)return db.queryForList(SELECT+(personal?"and a.sample=false ":"")+"and i.starts_at>=current_timestamp and i.state='Scheduled' order by i.starts_at,i.id limit 10",u);
  try{
   var start=YearMonth.parse(month).atDay(1);
   var z=zone(u);
   return db.queryForList(SELECT+"and i.starts_at>=? and i.starts_at<? order by i.starts_at,i.id",
      u,start.atStartOfDay(z).toOffsetDateTime(),start.plusMonths(1).atStartOfDay(z).toOffsetDateTime());
  }catch(DateTimeException ex){throw bad();}
 }
 private Map<String,Object> find(UUID u,UUID id){
  var row=db.queryForList(SELECT+"and i.id=?",u,id).stream().findFirst().orElseThrow(Interviews::missing);
  row.put("leads",db.queryForList("select lead_minutes from interview_reminders where user_id=? and interview_id=? order by lead_minutes desc",Integer.class,u,id));
  return row;
 }
 @GetMapping("/{id}")
 Map<String,Object> get(Principal p,@PathVariable UUID id){return find(applications.owner(p,false).id(),id);}

 private void log(UUID u,UUID app,String event){
  if(db.update("update applications set revision=revision+1,modified_at=current_timestamp where user_id=? and id=? and deleted_at is null",u,app)!=1)throw missing();
  db.update("""
    insert into application_history(user_id,application_id,revision,status,event)
    select user_id,id,revision,status,? from applications where user_id=? and id=?
    """,event,u,app);
 }
 @ExceptionHandler(DuplicateKeyException.class) @ResponseStatus(HttpStatus.CONFLICT)
 Map<String,String> duplicate(){return Map.of("code","DUPLICATE_ROUND");}

 @PostMapping @Transactional @ResponseStatus(HttpStatus.CREATED)
 Map<String,Object> create(Principal p,@Valid @RequestBody Round r){return save(p,r,UUID.randomUUID(),null);}
 @PutMapping("/{id}") @Transactional
 Map<String,Object> edit(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision,@Valid @RequestBody Round r){
  return save(p,r,id,revision);
 }
 private Map<String,Object> save(Principal p,Round r,UUID id,Integer revision){
  UUID u=applications.owner(p,true).id();
  var z=zone(u);
  var offsets=z.getRules().getValidOffsets(r.startsAt);
  List<Integer> leads=r.leads==null?List.of(1440,60):r.leads;
  if(!TYPES.contains(r.kind)||!validUrl(r.meetingUrl)||!z.getId().equals(r.zone)||offsets.size()!=1||
     r.startsAt.getYear()<1900||r.startsAt.getYear()>9998||r.startsAt.getSecond()!=0||r.startsAt.getNano()!=0||
     new HashSet<>(leads).size()!=leads.size()||
     ("Custom".equals(r.kind)&&(r.customTitle==null||r.customTitle.isBlank())))throw bad();
  var start=r.startsAt.atOffset(offsets.getFirst());
  if(db.queryForObject("select count(*) from applications where user_id=? and id=? and deleted_at is null",Integer.class,u,r.applicationId)!=1)throw missing();
  boolean reset=revision==null;
  String title="Custom".equals(r.kind)?r.customTitle:null;
  if(revision==null){
   db.update("""
    insert into interviews(id,user_id,application_id,kind,custom_title,starts_at,duration,state,meeting_url,venue,result,feedback,notes)
    values(?,?,?,?,?,?,?,?,?,?,?,?,?)
    """,id,u,r.applicationId,r.kind,title,start,r.duration,r.state,r.meetingUrl,r.venue,r.result,r.feedback,r.notes);
  }else{
   var before=find(u,id);
   if(!before.get("applicationId").equals(r.applicationId))throw bad();
   reset=!db.queryForObject("select starts_at from interviews where user_id=? and id=?",OffsetDateTime.class,u,id).isEqual(start);
   if(db.update("""
    update interviews set kind=?,custom_title=?,starts_at=?,duration=?,state=?,meeting_url=?,venue=?,result=?,feedback=?,notes=?,
    revision=revision+1,modified_at=current_timestamp where user_id=? and id=? and revision=?
    """,r.kind,title,start,r.duration,r.state,r.meetingUrl,r.venue,r.result,r.feedback,r.notes,u,id,revision)!=1)
     throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  }
  var old=db.queryForList("select lead_minutes from interview_reminders where user_id=? and interview_id=?",Integer.class,u,id);
  for(int lead:old)if(reset||!leads.contains(lead))
   db.update("delete from interview_reminders where user_id=? and interview_id=? and lead_minutes=?",u,id,lead);
  for(int lead:leads)if(reset||!old.contains(lead))
   db.update("insert into interview_reminders(id,user_id,interview_id,lead_minutes,due_at) values(?,?,?,?,?)",
     UUID.randomUUID(),u,id,lead,start.minusMinutes(lead));
  log(u,r.applicationId,revision==null?"ROUND_SCHEDULED":reset?"ROUND_RESCHEDULED":"ROUND_UPDATED");
  return find(u,id);
 }
 @DeleteMapping("/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void delete(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision){
  UUID u=applications.owner(p,true).id();
  var row=find(u,id);
  if(db.update("delete from interviews where user_id=? and id=? and revision=?",u,id,revision)!=1)
   throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  log(u,(UUID)row.get("applicationId"),"ROUND_DELETED");
 }
 @GetMapping("/reminders")
 List<Map<String,Object>> due(Principal p){
  return db.queryForList("""
   select r.id,i.id as "interviewId",r.lead_minutes as "leadMinutes",i.starts_at as "startsAt",a.company,a.title
   """+JOIN+"""
   join interview_reminders r on r.interview_id=i.id and r.user_id=i.user_id
   where i.user_id=? and i.state='Scheduled' and a.deleted_at is null and r.read_at is null
   and r.due_at<=current_timestamp and i.starts_at>current_timestamp order by i.starts_at,r.due_at desc
   """,applications.owner(p,false).id());
 }
 @PostMapping("/reminders/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
 void read(Principal p,@PathVariable UUID id){
  UUID u=applications.owner(p,false).id();
  if(db.update("update interview_reminders set read_at=coalesce(read_at,current_timestamp) where user_id=? and id=? and due_at<=current_timestamp and interview_id in (select i.id "+
    JOIN+" where i.user_id=? and a.deleted_at is null)",u,id,u)!=1)throw missing();
 }
 @GetMapping("/{id}/ics")
 ResponseEntity<String> calendar(Principal p,@PathVariable UUID id){
  var row=get(p,id);
  return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/calendar;charset=UTF-8"))
    .header("Content-Disposition","attachment; filename=interview.ics").cacheControl(CacheControl.noStore())
    .body(RoundCalendar.render(row));
 }
}
