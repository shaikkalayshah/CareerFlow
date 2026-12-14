package dev.careerflow;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/notifications")
class Notifications {
 private final JdbcTemplate db;
 private final Applications apps;
 private final AccountMail mail;
 private final TransactionTemplate tx;
 Notifications(JdbcTemplate db,Applications apps,AccountMail mail,TransactionTemplate tx){
  this.db=db;this.apps=apps;this.mail=mail;this.tx=tx;
 }
 record Settings(boolean enabled,boolean daily,boolean weekly,boolean email,
   @Min(0) @Max(23) int hour,@Min(1) @Max(30) int early,@Min(0) @Max(29) int late,@Min(1) @Max(90) int follow){}
 private Settings settings(UUID user){
  return db.query("select * from notification_settings where user_id=?",(r,n)->new Settings(
   r.getBoolean("enabled"),r.getBoolean("daily"),r.getBoolean("weekly"),r.getBoolean("email"),
   r.getInt("send_hour"),r.getInt("early"),r.getInt("late"),r.getInt("follow_days")),user)
   .stream().findFirst().orElse(new Settings(true,true,true,false,9,3,1,7));
 }
 private boolean previews(){
  try{mail.requireConfigured();return true;}catch(ResponseStatusException e){return false;}
 }
 @PutMapping("/preferences") @Transactional @ResponseStatus(NO_CONTENT)
 void save(Principal p,@Valid @RequestBody Settings s){
  if(s.early<=s.late||s.email&&!s.enabled)throw new ResponseStatusException(BAD_REQUEST);
  if(s.email)mail.requireConfigured();
  var u=apps.owner(p,true).id();
  db.update("delete from notification_settings where user_id=?",u);
  db.update("insert into notification_settings values(?,?,?,?,?,?,?,?,?)",u,s.enabled,s.daily,s.weekly,s.email,s.hour,s.early,s.late,s.follow);
  if(!s.email)db.update("update notices set mail_state='off' where user_id=? and mail_state='queued'",u);
 }
 private static final String VISIBLE=" from notices where user_id=? and event_key not like 'interview:%' ";
 @GetMapping
 Map<String,Object> list(Principal p,HttpSession session,@RequestParam(defaultValue="0") int offset){
  if(offset<0)throw new ResponseStatusException(BAD_REQUEST);
  UUID u=apps.owner(p,false).id();
  var rows=db.queryForList("select id,body,created_at,read_at,mail_state"+VISIBLE+"order by created_at desc,id limit 21 offset ?",u,offset);
  return Map.of("items",rows.subList(0,Math.min(rows.size(),20)),"more",rows.size()>20,"preferences",settings(u),
   "unread",db.queryForObject("select count(*)"+VISIBLE+"and read_at is null",Integer.class,u),
   "admin",Operations.admin(db,p,session).isPresent(),"mailbox",previews());
 }
 @PostMapping("/{id}/read") @ResponseStatus(NO_CONTENT)
 void read(Principal p,@PathVariable UUID id){
  if(db.update("update notices set read_at=coalesce(read_at,current_timestamp) where user_id=? and id=?",apps.owner(p,false).id(),id)==0)
   throw new ResponseStatusException(NOT_FOUND);
 }
 private void emit(UUID u,String key,String message,UUID app,UUID announcement,boolean email){
  db.update("""
   insert into notices(id,user_id,event_key,body,application_id,announcement_id,mail_state)
   select ?,?,?,?,?,?,? where not exists(select 1 from notices where user_id=? and event_key=?)
   """,UUID.randomUUID(),u,key,message,app,announcement,email?"queued":"off",u,key);
 }
 private int count(String sql,Object...args){return db.queryForObject("select count(*) from "+sql,Integer.class,args);}
 private ZoneId lock(UUID user){
  return db.queryForList("""
   select timezone from profiles join users on user_id=id where id=? and account_state='ACTIVE' for update
   """,String.class,user).stream().findFirst().map(ZoneId::of).orElse(null);
 }
 void generate(UUID u,Instant instant){
  ZoneId zone=lock(u);
  if(zone==null)return;
  var s=settings(u);
  if(!s.enabled)return;
  var now=instant.atZone(zone);
  LocalDate day=now.toLocalDate();
  for(var row:db.queryForList("select id,body from announcements where active=true and created_at>=? order by created_at for update",now.minusDays(30).toOffsetDateTime())){
   UUID id=(UUID)row.get("id");
   emit(u,"announcement:"+id,"Announcement · "+row.get("body"),null,id,false);
  }
  if(s.email)for(var row:db.queryForList("""
   select r.id,i.starts_at from interview_reminders r join interviews i on i.user_id=r.user_id and i.id=r.interview_id
   join applications a on a.user_id=i.user_id and a.id=i.application_id
   where r.user_id=? and i.state='Scheduled' and r.read_at is null and r.due_at<=? and i.starts_at>?
   and a.sample=false and a.deleted_at is null
   """,u,now.toOffsetDateTime(),now.toOffsetDateTime())){
   emit(u,"interview:"+row.get("id"),"Upcoming interview. Open CareerFlow for details.",null,null,true);
  }
  if(now.getHour()<s.hour)return;
  int due=0;
  for(int lead:List.of(s.early,s.late)){
   LocalDate date=day.plusDays(lead);
   for(var r:db.queryForList("select id,company,title from applications where user_id=? and deadline=? and sample=false and deleted_at is null and submitted_on is null",u,date)){
    UUID id=(UUID)r.get("id");due++;
    emit(u,"deadline:"+id+":"+date+":"+lead,"Apply by "+date+" · "+r.get("company")+" · "+r.get("title"),id,null,s.email);
   }
   for(var r:db.queryForList("select id,company,title from job_offers where user_id=? and deadline=?",u,date)){
    due++;
    emit(u,"offer:"+r.get("id")+":"+date+":"+lead,"Offer expires "+date+" · "+r.get("company")+" · "+r.get("title"),null,null,s.email);
   }
  }
  for(var r:db.queryForList("""
   select id,company,title from applications where user_id=? and deleted_at is null and sample=false
   and status not in ('Rejected','Withdrawn','Offer Declined','Joined','Offer Accepted')
   and (follow_up=? or (follow_up is null and submitted_on=? and first_response_on is null and status in ('Applied','Under Review','No Response')))
   """,u,day,day.minusDays(s.follow))){
   UUID id=(UUID)r.get("id");due++;
   emit(u,"follow:"+id+":"+day,"Review follow-up · "+r.get("company")+" · "+r.get("title"),id,null,s.email);
  }
  if(s.daily){
   int rounds=count("""
    interviews i join applications a on i.application_id=a.id where i.user_id=? and a.deleted_at is null
    and a.sample=false and i.state='Scheduled' and i.starts_at>=? and i.starts_at<?
    """,u,day.atStartOfDay(zone).toOffsetDateTime(),day.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
   emit(u,"daily:"+day,"Today · "+rounds+" interviews and "+due+" deadline or follow-up reminders.",null,null,s.email);
  }
  if(s.weekly&&day.getDayOfWeek()==DayOfWeek.SUNDAY){
   int submissions=count("applications where user_id=? and deleted_at is null and sample=false and submitted_on between ? and ?",u,day.minusDays(6),day);
   int goal=db.queryForObject("select weekly_goal from profiles where user_id=?",Integer.class,u);
   emit(u,"weekly:"+day,"Weekly report · "+submissions+" applications submitted toward a goal of "+goal+".",null,null,s.email);
  }
 }
 void deliver(UUID u,UUID id){
  ZoneId zone=lock(u);
  if(zone==null||!settings(u).email)return;
  LocalDate day=LocalDate.now(zone);
  var rows=db.queryForList("select attempts,body from notices where user_id=? and id=? and mail_state='queued' for update",u,id);
  if(rows.isEmpty())return;
  String state="limited";
  if(count("notices where user_id=? and mail_day=?",u,day)<Operations.cap(db,"emails",10)){
   try{
    mail.preview(id,(String)rows.getFirst().get("body"));
    state="preview";
   }catch(ResponseStatusException failure){state=(int)rows.getFirst().get("attempts")>=2?"failed":"queued";}
  }
  db.update("update notices set mail_state=?,attempts=attempts+1,mail_day=? where id=? and user_id=?",state,state.equals("preview")?day:null,id,u);
 }
 private void attempt(Runnable work){
  try{tx.executeWithoutResult(status->work.run());}
  catch(RuntimeException ex){db.update("insert into audit_events(action_code) values('REMINDER_FAILURE')");}
 }
 @Scheduled(initialDelay=60000,fixedDelay=60000)
 void tick(){
  Instant now=Instant.now();
  UUID cursor=null;
  while(true){
   var users=cursor==null?db.queryForList("select id from users where account_state='ACTIVE' order by id limit 100",UUID.class):
    db.queryForList("select id from users where account_state='ACTIVE' and id>? order by id limit 100",UUID.class,cursor);
   if(users.isEmpty())break;
   for(UUID u:users)attempt(()->generate(u,now));
   cursor=users.getLast();
   if(users.size()<100)break;
  }
  for(var row:db.queryForList("""
    select n.id,n.user_id from notices n join users u on u.id=n.user_id
    where mail_state='queued' and u.account_state='ACTIVE' order by n.created_at,n.id limit 100
    """))attempt(()->deliver((UUID)row.get("user_id"),(UUID)row.get("id")));
 }
}
