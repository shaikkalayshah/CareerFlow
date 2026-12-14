package dev.careerflow;

import java.security.Principal;
import java.util.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class AccountPreferences {
 private final JdbcTemplate db;
 private final FactorService factors;
 private final BCryptPasswordEncoder passwords;
 private final ProfileController profiles;
 private final BrowserSessions browser;
 AccountPreferences(JdbcTemplate db,FactorService factors,BCryptPasswordEncoder passwords,ProfileController profiles,BrowserSessions browser){
  this.db=db;this.factors=factors;this.passwords=passwords;this.profiles=profiles;this.browser=browser;
 }
 record Proof(@NotBlank @Size(max=72) String password,@Size(max=24) String code,@Size(max=10) String confirmation){}
 private UUID authorize(Principal p,Proof proof){
  var row=db.queryForMap("select id,password_hash from users where email=? and account_state='ACTIVE' for update",p.getName());
  var id=(UUID)row.get("id");
  if(!passwords.matches(proof.password,row.get("password_hash").toString()))throw FactorService.invalid();
  if(factors.enabled(id)){
   if(proof.code==null)throw FactorService.invalid();
   factors.check(id,proof.code);
  }
  return id;
 }

 @GetMapping("/me/alerts")
 List<Map<String,Object>> alerts(Principal p){
  return db.queryForList("""
   select id,created_at as "createdAt" from login_alerts
   where user_id=(select id from users where email=?) and read_at is null order by created_at desc limit 20
   """,p.getName());
 }
 @PostMapping("/me/alerts/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
 void read(Principal p,@PathVariable UUID id){
  if(db.update("update login_alerts set read_at=current_timestamp where user_id=(select id from users where email=?) and id=?",p.getName(),id)!=1)
   throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 }

 @PostMapping("/security/export") @Transactional
 ResponseEntity<Map<String,Object>> exportData(Principal p,@Valid @RequestBody Proof proof){
  UUID id=authorize(p,proof);
  var data=new LinkedHashMap<String,Object>();
  data.put("profile",profiles.me(p));
  data.put("assistantHistory",Assistant.export(db,id));
  data.put("notices",db.queryForList("select body,created_at,read_at,mail_state from notices where user_id=?",id));
  data.put("notificationSettings",db.queryForList("select * from notification_settings where user_id=?",id));
  data.put("account",db.queryForMap("select account_state,created_at,verified_at from users where id=?",id));
  data.put("applications",db.queryForList("""
    select id,company,title,status,reference_code,submitted_on,location,notes,revision,modified_at,deleted_at,sample,description,required_skills,posting_url,company_website,deadline,work_mode,
    employment_type,experience,salary_min,salary_max,currency,recruiter_name,recruiter_email,recruiter_phone,
    application_source,resume_version,priority,follow_up,rating,tags,first_response_on
    from applications where user_id=? order by modified_at
    """,id));
  data.put("interviews",db.queryForList("select * from interviews where user_id=? order by starts_at",id));
  data.put("interviewReminders",db.queryForList("select * from interview_reminders where user_id=?",id));
  data.put("savedJobs",db.queryForList("select s.job_id,s.saved_at,j.source,j.company,j.title,j.url from saved_jobs s join job_listings j on j.id=s.job_id where s.user_id=?",id));
  data.put("jobReports",db.queryForList("select job_id,category,state,reported_at from job_reports where user_id=?",id));
  data.put("jobPreferences",db.queryForList("select experience_level,alerts,threshold,dismissed_on from job_preferences where user_id=?",id));
  data.put("practiceReviews",db.queryForList("select question_id,response,state,updated_at from practice_reviews where user_id=?",id));
  data.put("testAttempts",db.queryForList("select id,test_id,earned,possible,submitted_at from test_attempts where user_id=?",id));
  data.put("testAnswers",db.queryForList("select attempt_id,test_id,position_no,chosen from attempt_answers where user_id=?",id));
  data.put("offers",db.queryForList("select * from job_offers where user_id=?",id));
  data.put("offerLinks",db.queryForList("select offer_id,application_id from offer_links where user_id=?",id));
  data.put("offerRatings",db.queryForList("select offer_id,criterion,rating from offer_ratings where user_id=?",id));
  data.put("offerWeights",db.queryForList("select criterion,importance from comparison_weights where user_id=?",id));
  data.put("history",db.queryForList("select application_id,revision,status,event,previous_status,changed_fields,changed_at from application_history where user_id=? order by changed_at",id));
  data.put("resumeFiles",db.queryForList("select id,label,collection_name,version_number,created_at,file_size,pages from resume_files where user_id=?",id));
  data.put("resumeVersions",db.queryForList("select label,created_at from resume_versions where user_id=?",id));
  data.put("providers",db.queryForList("select provider,subject from oauth_accounts where user_id=?",id));
  data.put("sessions",db.queryForList("select started_at,expires_at,remembered from sessions where user_id=? and pending=false",id));
  data.put("alerts",db.queryForList("select created_at,read_at from login_alerts where user_id=?",id));
  data.put("devices",db.queryForList("select last_seen from login_devices where user_id=?",id));
  data.put("twoFactor",db.queryForList("select enabled_at from factors where user_id=?",id));
  return ResponseEntity.ok().cacheControl(CacheControl.noStore())
    .header("Content-Disposition","attachment; filename=careerflow-data.json").body(data);
 }

 @PostMapping("/security/delete") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void deleteAccount(Principal p,@Valid @RequestBody Proof proof,HttpServletRequest req,HttpServletResponse res){
  if(!"DELETE".equals(proof.confirmation))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID id=authorize(p,proof);
  db.update("delete from users where id=?",id);
  LoginSessions.clear(req);
  browser.expire(res);
 }

 @PostMapping("/me/samples") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void samples(Principal p){
  UUID user=db.queryForObject("select id from users where email=? for update",UUID.class,p.getName());
  if(db.queryForObject("select count(*) from applications where user_id=? and sample=true",Integer.class,user)>0)return;
  for(var sample:List.of(List.of("Cedar Kite Labs","Backend Associate","Interview"),
      List.of("Fern Circuit","Graduate Engineer","Applied"),List.of("North Prism","UI Developer","Saved"))){
   UUID id=UUID.randomUUID();
   db.update("""
    insert into applications(id,user_id,company,title,status,submitted_on,sample)
    values(?,?,?,?,?,?,true)
    """,id,user,sample.get(0),sample.get(1),sample.get(2),sample.get(2).equals("Saved")?null:java.time.LocalDate.now());
   db.update("insert into application_history(user_id,application_id,revision,status,event) values(?,?,1,?,'SAMPLE')",user,id,sample.get(2));
  }
 }
 @DeleteMapping("/me/samples") @ResponseStatus(HttpStatus.NO_CONTENT)
 void removeSamples(Principal p){
  db.update("delete from applications where sample=true and user_id=(select id from users where email=?)",p.getName());
 }
}
