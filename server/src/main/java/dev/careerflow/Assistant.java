package dev.careerflow;

import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/assistant")
class Assistant {
 private final JdbcTemplate db;
 private final Applications apps;
 private final Analytics analytics;
 private final int text,voice;
 Assistant(JdbcTemplate db,Applications apps,Analytics analytics,
   @Value("${ASSISTANT_TEXT_LIMIT:20}") int text,@Value("${ASSISTANT_VOICE_LIMIT:3}") int voice){
  this.db=db;this.apps=apps;this.analytics=analytics;
  this.text=Math.min(20,text);this.voice=Math.min(3,voice);
 }
 record Request(@NotBlank String task,@NotNull @Size(max=5000) String prompt,Boolean useProfile,
  Boolean useMetrics,Boolean consent,UUID applicationId,UUID resumeId,UUID parentId,Integer position){}
 private static final String SELECT="""
  select request_key as id,task,prompt,reply,context_label as "contextLabel",questions,
  parent_id as "parentId",position_no as "position",created_at as "createdAt",expires_at as "expiresAt"
  from assistant_turns where user_id=? and expires_at>current_timestamp
  """;
 static List<Map<String,Object>> export(JdbcTemplate db,UUID user){
  return db.queryForList(SELECT+" order by created_at",user);
 }
 private int left(Applications.Owner owner,String kind){
  int used=db.queryForObject("select count(*) from assistant_usage where user_id=? and local_day=? and kind=?",
    Integer.class,owner.id(),owner.today(),kind);
  return Math.max(0,(kind.equals("text")?Operations.cap(db,"texts",text):Operations.cap(db,"voices",voice))-used);
 }
 @GetMapping
 Map<String,Object> list(Principal p,@RequestParam(defaultValue="0") int offset){
  var owner=apps.owner(p,false);
  if(offset<0)throw new ResponseStatusException(BAD_REQUEST);
  var rows=db.queryForList(SELECT+" and parent_id is null order by created_at desc,request_key limit 21 offset ?",owner.id(),offset);
  return Map.of("today",owner.today(),"items",rows.subList(0,Math.min(rows.size(),20)),"more",rows.size()>20,
    "textLeft",left(owner,"text"),"voiceLeft",left(owner,"voice"),"mode","Local rules");
 }
 private Map<String,Object> one(String sql,UUID owner,UUID id){
  return db.queryForList(sql,owner,id).stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
 }
 private Map<String,Object> detail(UUID owner,UUID id){
  var result=one(SELECT+" and request_key=?",owner,id);
  if(result.get("questions")!=null)result.put("answers",db.queryForList(SELECT+" and parent_id=? order by position_no",owner,id));
  return result;
 }
 @GetMapping("/{id}")
 Map<String,Object> read(Principal p,@PathVariable UUID id){return detail(apps.owner(p,false).id(),id);}

 @PostMapping @Transactional
 Map<String,Object> submit(Principal p,@RequestHeader("Idempotency-Key") UUID key,@Valid @RequestBody Request req){
  var owner=apps.owner(p,true);
  UUID user=owner.id();
  boolean context=Boolean.TRUE.equals(req.useProfile)||Boolean.TRUE.equals(req.useMetrics)||req.applicationId!=null||req.resumeId!=null;
  if(context&&!Boolean.TRUE.equals(req.consent))throw new ResponseStatusException(FORBIDDEN);
  if(!CareerGuide.TASKS.contains(req.task))throw new ResponseStatusException(BAD_REQUEST);
  String digest=AccountAccess.digest(req.toString());
  if(db.queryForObject("select count(*) from assistant_usage where user_id=? and request_key=?",Integer.class,user,key)>0){
   if(db.queryForObject("select count(*) from assistant_turns where user_id=? and request_key=? and digest=? and expires_at>current_timestamp",
     Integer.class,user,key,digest)==0)throw new ResponseStatusException(CONFLICT);
   return detail(user,key);
  }
  String kind=req.task.equals("voice")?"voice":"text";
  if(left(owner,kind)==0)throw new ResponseStatusException(TOO_MANY_REQUESTS);
  String reply,questions=null;
  var labels=new ArrayList<String>();
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  var expires=now.plusDays(90);
  if(req.task.equals("answer")){
   if(context||req.parentId==null||req.position==null||req.prompt.isBlank())throw new ResponseStatusException(BAD_REQUEST);
   var parent=detail(user,req.parentId);
   if(parent.get("questions")==null)throw new ResponseStatusException(BAD_REQUEST);
   if(req.position!=((List<?>)parent.get("answers")).size()+1||req.position>3)throw new ResponseStatusException(CONFLICT);
   expires=db.queryForObject("select expires_at from assistant_turns where user_id=? and request_key=?",OffsetDateTime.class,user,req.parentId);
   reply=CareerGuide.star(req.prompt);
   labels.add("Written answer");
  }else{
   if(req.parentId!=null||req.position!=null)throw new ResponseStatusException(BAD_REQUEST);
   var guide=CareerGuide.respond(req.task,req.prompt,context(p,user,req,labels));
   reply=guide.text();
   if(!guide.questions().isEmpty())questions=String.join("\n",guide.questions());
  }
  db.update("insert into assistant_usage(user_id,request_key,local_day,kind) values(?,?,?,?)",user,key,owner.today(),kind);
  db.update("""
   insert into assistant_turns(user_id,request_key,task,prompt,reply,questions,context_label,parent_id,position_no,digest,created_at,expires_at)
   values(?,?,?,?,?,?,?,?,?,?,?,?)
   """,user,key,req.task,req.prompt,reply,questions,labels.isEmpty()?"Prompt only":String.join(" · ",labels),
    req.parentId,req.position,digest,now,expires);
  return detail(user,key);
 }
 private CareerGuide.Context context(Principal p,UUID user,Request req,List<String> labels){
  String role=null,company=null,skills=null,required=null,resume=null,metrics=null;
  if(Boolean.TRUE.equals(req.useProfile)){
   var profile=db.queryForMap("select preferred_role,skills from profiles where user_id=?",user);
   role=(String)profile.get("preferred_role");skills=(String)profile.get("skills");labels.add("Profile");
  }
  if(req.applicationId!=null){
   var app=one("select title,company,required_skills,description from applications where user_id=? and id=? and deleted_at is null",user,req.applicationId);
   role=(String)app.get("title");company=(String)app.get("company");
   required=Objects.toString(app.get("required_skills"),"");
   if(required.isBlank()||Arrays.stream(required.split("[,;\r\n]")).anyMatch(s->s.length()>120)||required.split("[,;\r\n]").length>100)
    required=JobMatch.skills(required+" "+Objects.toString(app.get("description"),""));
   labels.add("Application");
  }
  if(req.resumeId!=null){
   resume=Objects.toString(one("select extracted_text from resume_files where user_id=? and id=?",user,req.resumeId).get("extracted_text"),"");
   labels.add("Resume");
  }
  if(Boolean.TRUE.equals(req.useMetrics)){
   var stats=analytics.summary(p,null,null);
   int count=(int)stats.get("weekly"),goal=(int)stats.get("goal");
   metrics="This week you submitted "+count+" of "+goal+" planned applications. "+
     (count>=goal?"Goal reached. Review replies and prepare for the next interview.":"Pick one suitable opening today and tailor a project example.");
   labels.add("Weekly progress");
  }
  return new CareerGuide.Context(role==null?null:role.replaceAll("\\R"," "),company,skills,required,resume,metrics,null);
 }
 @DeleteMapping @Transactional @ResponseStatus(NO_CONTENT)
 void clear(Principal p){db.update("delete from assistant_turns where user_id=?",apps.owner(p,true).id());}
 @Scheduled(fixedDelay=3600000) @Transactional
 void expire(){
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  db.update("delete from assistant_turns where expires_at<=?",now);
  db.update("delete from assistant_usage where created_at<?",now.minusDays(91));
 }
}
