package dev.careerflow;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/admin")
class Operations {
 private final JdbcTemplate db;
 private final ApiMetrics metrics;
 private final JobFeed feed;
 Operations(JdbcTemplate db,ApiMetrics metrics,JobFeed feed){this.db=db;this.metrics=metrics;this.feed=feed;}
 static int cap(JdbcTemplate db,String column,int upper){
  if(!Set.of("texts","voices","emails","resumes","bookmarks").contains(column))throw new IllegalArgumentException();
  return Math.min(upper,db.queryForObject("select "+column+" from operational_limits where id=1",Integer.class));
 }
 static Optional<UUID> admin(JdbcTemplate db,Principal p,HttpSession session){
  return db.queryForList("""
   select u.id from users u join administrators a on a.user_id=u.id join sessions s on s.user_id=u.id
   join factors f on f.user_id=u.id where u.email=? and u.account_state='ACTIVE' and s.digest=?
   and s.mfa_verified=true and s.pending=false and s.expires_at>current_timestamp
   """,UUID.class,p.getName(),AccountAccess.digest(session.getId())).stream().findFirst();
 }
 private UUID require(Principal p,HttpSession session){
  return admin(db,p,session).orElseThrow(()->new ResponseStatusException(FORBIDDEN));
 }
 private long count(String sql){return db.queryForObject("select count(*) from "+sql,Long.class);}
 @GetMapping("/{section}")
 Map<String,Object> page(Principal p,HttpSession session,@PathVariable String section,@RequestParam(defaultValue="0") int offset){
  require(p,session);
  if(offset<0)throw new ResponseStatusException(BAD_REQUEST);
  if(section.equals("overview"))return Map.of("accounts",count("users"),"suspended",count("users where account_state='SUSPENDED'"),
    "reports",count("job_reports where state='Open'"),"feed",feed.state,"api",metrics.snapshot(),
    "assistant",db.queryForList("select kind,count(*) as requests from assistant_usage group by kind"),
    "limits",db.queryForMap("select texts,voices,emails,resumes,bookmarks from operational_limits where id=1"),
    "mailFailures",count("notices where mail_state='failed'"),"database","Connected");
  String sql=switch(section){
   case "users"->"select id,email,account_state as state,exists(select 1 from administrators a where a.user_id=u.id) as protected_account from users u order by created_at desc,id";
   case "jobs"->"select id,company,title,source,hidden from job_listings order by published_at desc,id";
   case "reports"->"select j.id,j.company,j.title,j.hidden,r.category,r.state,count(*) as reports from job_reports r join job_listings j on j.id=r.job_id group by j.id,j.company,j.title,j.hidden,r.category,r.state order by r.state,j.id,r.category";
   case "questions"->"select id,category,topic,difficulty,prompt,guidance,archived from practice_questions order by id desc";
   case "aptitude"->"select t.id,t.title,t.archived,i.position_no,i.prompt,i.choice_a,i.choice_b,i.choice_c,i.choice_d,i.solution,i.explanation from aptitude_tests t join aptitude_items i on t.id=i.test_id order by t.id,i.position_no";
   case "announcements"->"select id,body,active,created_at from announcements order by created_at desc,id";
   case "logs"->"select action_code,target,created_at from audit_events order by id desc";
   default->throw new ResponseStatusException(NOT_FOUND);
  };
  var rows=db.queryForList(sql+" limit 21 offset ?",offset);
  return Map.of("items",rows.subList(0,Math.min(20,rows.size())),"more",rows.size()>20);
 }
 private void audit(UUID actor,String action,Object target){
  db.update("insert into audit_events(actor,action_code,target) values(?,?,?)",actor,action,String.valueOf(target));
 }
 record Target(@NotBlank @Size(max=80) String id){}
 @PostMapping("/{action:suspend|activate|hide|restore|resolve|withdraw|archiveQuestion|openQuestion|archiveTest|openTest}")
 @Transactional @ResponseStatus(NO_CONTENT)
 void change(Principal p,HttpSession session,@PathVariable String action,@RequestBody @Valid Target target){
  UUID actor=require(p,session);
  String id=target.id;
  int changed;
  try{
   changed=switch(action){
    case "suspend","activate"->{
     UUID user=UUID.fromString(id);
     boolean block=action.equals("suspend");
     int n=db.update("""
      update users set account_state=? where id=? and account_state=? and verified_at is not null
      and not exists(select 1 from administrators where user_id=?)
      """,block?"SUSPENDED":"ACTIVE",user,block?"ACTIVE":"SUSPENDED",user);
     if(n==1){
      db.update("delete from sessions where user_id=?",user);
      db.update("delete from verification_tokens where user_id=?",user);
     }
     yield n;
    }
    case "hide","restore"->db.update("update job_listings set hidden=? where id=? and hidden=?",action.equals("hide"),id,action.equals("restore"));
    case "resolve"->db.update("update job_reports set state='Resolved' where job_id=? and state='Open'",id);
    case "withdraw"->{
     UUID key=UUID.fromString(id);
     int n=db.update("update announcements set active=false where id=? and active=true",key);
     db.update("delete from notices where announcement_id=?",key);
     yield n;
    }
    case "archiveQuestion","openQuestion"->db.update("update practice_questions set archived=? where id=?",action.startsWith("archive"),Integer.valueOf(id));
    case "archiveTest","openTest"->db.update("update aptitude_tests set archived=? where id=?",action.startsWith("archive"),id);
    default->throw new ResponseStatusException(BAD_REQUEST);
   };
  }catch(IllegalArgumentException e){throw new ResponseStatusException(BAD_REQUEST);}
  if(changed==0)throw new ResponseStatusException(CONFLICT);
  audit(actor,action,id);
 }
 record Limits(@NotNull @Min(0) @Max(20) Integer texts,@NotNull @Min(0) @Max(3) Integer voices,
  @NotNull @Min(0) @Max(10) Integer emails,@NotNull @Min(0) @Max(20) Integer resumes,@NotNull @Min(0) @Max(500) Integer bookmarks){}
 @PostMapping("/limits") @Transactional @ResponseStatus(NO_CONTENT)
 void limits(Principal p,HttpSession session,@Valid @RequestBody Limits l){
  UUID actor=require(p,session);
  db.update("update operational_limits set texts=?,voices=?,emails=?,resumes=?,bookmarks=? where id=1",l.texts,l.voices,l.emails,l.resumes,l.bookmarks);
  audit(actor,"limits","global");
 }
 record Message(@NotBlank @Size(max=800) String body){}
 @PostMapping("/announce") @Transactional @ResponseStatus(NO_CONTENT)
 void announce(Principal p,HttpSession session,@Valid @RequestBody Message m){
  UUID actor=require(p,session),id=UUID.randomUUID();
  db.update("insert into announcements(id,body) values(?,?)",id,m.body);
  audit(actor,"announce",id);
 }
 record Question(@NotNull @Pattern(regexp="Technical|HR") String category,@NotBlank @Size(max=64) String topic,
  @NotBlank @Size(max=24) String difficulty,@NotBlank @Size(max=3000) String prompt,@NotBlank @Size(max=5000) String guidance){}
 @PostMapping("/question") @Transactional @ResponseStatus(NO_CONTENT)
 void question(Principal p,HttpSession session,@Valid @RequestBody Question q){
  UUID actor=require(p,session);
  int id=db.queryForObject("select nextval('question_numbers')",Integer.class);
  db.update("insert into practice_questions(id,category,topic,difficulty,prompt,guidance) values(?,?,?,?,?,?)",id,q.category,q.topic,q.difficulty,q.prompt,q.guidance);
  audit(actor,"question",id);
 }
 record Quiz(@NotBlank @Size(max=100) String title,@NotBlank @Size(max=3000) String prompt,
  @NotNull @Size(min=4,max=4) List<@NotBlank @Size(max=240) String> choices,
  @NotNull @Min(0) @Max(3) Integer solution,@NotBlank @Size(max=3000) String explanation){}
 @PostMapping("/test") @Transactional @ResponseStatus(NO_CONTENT)
 void quiz(Principal p,HttpSession session,@Valid @RequestBody Quiz q){
  UUID actor=require(p,session);
  if(new HashSet<>(q.choices).size()!=4)throw new ResponseStatusException(BAD_REQUEST);
  String id=UUID.randomUUID().toString().replace("-","");
  db.update("insert into aptitude_tests(id,title) values(?,?)",id,q.title);
  db.update("insert into aptitude_items values(?,1,?,?,?,?,?,?,?)",id,q.prompt,q.choices.get(0),q.choices.get(1),q.choices.get(2),q.choices.get(3),q.solution,q.explanation);
  audit(actor,"test",id);
 }
}
