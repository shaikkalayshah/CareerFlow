package dev.careerflow;

import java.security.Principal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/prep")
class Preparation {
 private final JdbcTemplate db;
 private final Applications applications;
 Preparation(JdbcTemplate db,Applications applications){this.db=db;this.applications=applications;}
 private UUID owner(Principal p,boolean lock){return applications.owner(p,lock).id();}
 private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
 private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST);}
 static Double percentage(long earned,long possible){
  return possible==0?null:Math.round(earned*1000.0/possible)/10.0;
 }
 private static final String REVIEWS="""
   from practice_questions q left join practice_reviews r on q.id=r.question_id and r.user_id=?
   """;
 @GetMapping("/summary")
 Map<String,Object> summary(Principal p){
  UUID u=owner(p,false);
  var topics=db.queryForList("""
   select q.topic,count(*) as total,count(r.question_id) as practiced,
   count(case when r.state='Ready' then 1 end) as ready
   """+REVIEWS+" where q.archived=false group by q.topic order by q.topic",u);
  var tests=db.queryForList("""
   select t.id,t.title,count(i.position_no) as possible,
   (select max(a.earned) from test_attempts a where a.user_id=? and a.test_id=t.id) as best,
   (select count(*) from test_attempts a where a.user_id=? and a.test_id=t.id) as attempts
   from aptitude_tests t join aptitude_items i on i.test_id=t.id where t.archived=false group by t.id,t.title order by t.title
   """,u,u);
  var result=new LinkedHashMap<String,Object>();
  long possible=sum(tests,"possible"),earned=sum(tests,"best");
  result.put("possible",possible);result.put("earned",earned);result.put("score",percentage(earned,possible));
  result.put("topics",topics);result.put("tests",tests);
  result.put("tracks",db.queryForList("select track,topic from practice_tracks order by track,topic"));
  for(String key:List.of("practiced","ready","total"))result.put(key,sum(topics,key));
  return result;
 }
 private static long sum(List<Map<String,Object>> items,String key){
  return items.stream().map(r->(Number)r.get(key)).filter(Objects::nonNull).mapToLong(Number::longValue).sum();
 }
 private Map<String,Object> page(String select,String from,String order,List<Object> args,int offset,int limit){
  if(offset<0||limit<1||limit>50)throw bad();
  long total=db.queryForObject("select count(*) "+from,Long.class,args.toArray());
  args.add(limit);args.add(offset);
  return Map.of("total",total,"items",db.queryForList(select+" "+from+" "+order+" limit ? offset ?",args.toArray()));
 }
 record Filter(String category,String role,String topic,String q,String state){}
 @GetMapping("/questions")
 Map<String,Object> questions(Principal p,@ModelAttribute Filter f,@RequestParam(defaultValue="0") int offset,
  @RequestParam(defaultValue="10") int limit){
  var args=new ArrayList<Object>();args.add(owner(p,false));
  String from=REVIEWS+" where q.archived=false";
  if(f.category!=null&&!f.category.isBlank()){from+=" and q.category=?";args.add(f.category);}
  if(f.role!=null&&!f.role.isBlank()){
   from+=" and exists(select 1 from practice_tracks t where t.track=? and t.topic=q.topic)";args.add(f.role);
  }
  if(f.topic!=null&&!f.topic.isBlank()){from+=" and q.topic=?";args.add(f.topic);}
  if("Practiced".equals(f.state))from+=" and r.question_id is not null";
  else if(f.state!=null&&!f.state.isBlank()){from+=" and coalesce(r.state,'New')=?";args.add(f.state);}
  if(f.q!=null&&!f.q.isBlank()){
   if(f.q.length()>160)throw bad();
   String term="%"+f.q.strip().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
   from+=" and (lower(q.prompt) like ? escape '!' or lower(q.topic) like ? escape '!')";
   args.add(term);args.add(term);
  }
  return page("select q.id,q.category,q.topic,q.difficulty,q.prompt,coalesce(r.state,'New') as state",from,"order by q.id",args,offset,limit);
 }
 @GetMapping("/questions/{id}")
 Map<String,Object> question(Principal p,@PathVariable int id){
  return db.queryForList("""
   select q.id,q.category,q.topic,q.difficulty,q.prompt,q.guidance,coalesce(r.state,'New') as state,r.response as answer
   """+REVIEWS+" where q.archived=false and q.id=?",owner(p,false),id).stream().findFirst().orElseThrow(Preparation::missing);
 }
 record Review(@NotBlank @Size(max=5000) String answer,@NotNull @Pattern(regexp="Review|Ready") String state){}
 @PutMapping("/questions/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void review(Principal p,@PathVariable int id,@Valid @RequestBody Review input){
  UUID u=owner(p,true);
  if(input.answer.indexOf(0)>=0)throw bad();
  if(db.update("update practice_reviews set response=?,state=?,updated_at=current_timestamp where user_id=? and question_id=?",
    input.answer.strip(),input.state,u,id)==0&&db.update("""
    insert into practice_reviews(user_id,question_id,response,state) select ?,id,?,? from practice_questions where archived=false and id=?
    """,u,input.answer.strip(),input.state,id)!=1)throw missing();
 }
 @DeleteMapping("/questions/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 void reset(Principal p,@PathVariable int id){
  db.update("delete from practice_reviews where user_id=? and question_id=?",owner(p,false),id);
 }
 private void requireOpen(String id){if(db.queryForObject("select count(*) from aptitude_tests where id=? and archived=false",Integer.class,id)==0)throw missing();}
 record Item(int number,String prompt,List<String> choices,Integer solution,String explanation){}
 private List<Item> items(String id,boolean graded){
  var rows=db.query("select * from aptitude_items where test_id=? order by position_no",(r,n)->
    new Item(r.getInt("position_no"),r.getString("prompt"),List.of(r.getString("choice_a"),r.getString("choice_b"),
     r.getString("choice_c"),r.getString("choice_d")),graded?r.getInt("solution"):null,graded?r.getString("explanation"):null),id);
  if(rows.isEmpty())throw missing();
  return rows;
 }
 @GetMapping("/tests/{id}")
 List<Map<String,Object>> test(@PathVariable String id){
  requireOpen(id);
  return items(id,false).stream().map(i->Map.<String,Object>of("number",i.number,"prompt",i.prompt,"choices",i.choices)).toList();
 }
 record Submission(@NotNull @Size(min=1,max=100) Map<String,@NotNull @Min(0) @Max(3) Integer> answers){}
 private Map<String,Integer> answers(UUID u,UUID attempt){
  Map<String,Integer> values=new LinkedHashMap<>();
  db.query("select position_no,chosen from attempt_answers where user_id=? and attempt_id=? order by position_no",
   (org.springframework.jdbc.core.RowCallbackHandler)r->values.put(r.getString(1),r.getInt(2)),u,attempt);
  return values;
 }
 @PostMapping("/tests/{id}/submit") @Transactional
 Map<String,Object> submit(Principal p,@PathVariable String id,@RequestHeader("Idempotency-Key") UUID key,
   @Valid @RequestBody Submission input){
  UUID u=owner(p,true);
  var prior=db.queryForList("select id,test_id from test_attempts where user_id=? and request_key=?",u,key);
  if(!prior.isEmpty()){
   UUID attempt=(UUID)prior.getFirst().get("id");
   if(!id.equals(prior.getFirst().get("test_id"))||!answers(u,attempt).equals(input.answers))
    throw new ResponseStatusException(HttpStatus.CONFLICT);
   return result(u,attempt);
  }
  requireOpen(id);
  var questions=items(id,true);
  if(questions.size()!=input.answers.size())throw bad();
  int earned=0;
  for(var item:questions){
   Integer chosen=input.answers.get(String.valueOf(item.number));
   if(chosen==null)throw bad();
   if(chosen.equals(item.solution))earned++;
  }
  UUID attempt=UUID.randomUUID();
  db.update("insert into test_attempts(id,user_id,test_id,request_key,earned,possible) values(?,?,?,?,?,?)",attempt,u,id,key,earned,questions.size());
  for(var item:questions)db.update("insert into attempt_answers(user_id,attempt_id,test_id,position_no,chosen) values(?,?,?,?,?)",
    u,attempt,id,item.number,input.answers.get(String.valueOf(item.number)));
  return result(u,attempt);
 }
 private static final String HEADER="select a.id,a.test_id as \"testId\",t.title,a.earned,a.possible,a.submitted_at as \"submittedAt\"";
 private static final String HISTORY="from test_attempts a join aptitude_tests t on a.test_id=t.id where a.user_id=?";
 @GetMapping("/results")
 Map<String,Object> history(Principal p,@RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="10") int limit){
  var args=new ArrayList<Object>();args.add(owner(p,false));
  return page(HEADER,HISTORY,"order by a.submitted_at desc,a.id",args,offset,limit);
 }
 @GetMapping("/results/{id}")
 Map<String,Object> get(Principal p,@PathVariable UUID id){return result(owner(p,false),id);}
 private Map<String,Object> result(UUID u,UUID id){
  var result=db.queryForList(HEADER+" "+HISTORY+" and a.id=?",u,id).stream().findFirst().orElseThrow(Preparation::missing);
  result.put("answers",answers(u,id));result.put("items",items((String)result.get("testId"),true));
  result.put("score",percentage((Integer)result.get("earned"),(Integer)result.get("possible")));
  return result;
 }
}
