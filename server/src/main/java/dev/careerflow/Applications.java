package dev.careerflow;

import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static dev.careerflow.ApplicationEntry.*;

@RestController
@EnableScheduling
@RequestMapping("/api/v1")
class Applications {
 private final JdbcTemplate db;
 Applications(JdbcTemplate db){this.db=db;}

 record Owner(UUID id,LocalDate today,String currency){}
 Owner owner(Principal p,boolean lock){
  return db.queryForObject("select id,timezone,currency from users join profiles on user_id=id where email=?"+
   (lock?" for update":""),(r,n)->new Owner((UUID)r.getObject(1),LocalDate.now(ZoneId.of(r.getString(2))),r.getString(3)),p.getName());
 }
 private void history(UUID user,UUID id,String event,String before,String changes){
  db.update("""
   insert into application_history(user_id,application_id,revision,status,event,previous_status,changed_fields)
   select user_id,id,revision,status,?,?,? from applications where user_id=? and id=?
   """,event,before,changes,user,id);
 }

 record Filters(String q,String status,String priority,String workMode,String source,String sort,
                LocalDate from,LocalDate to,Boolean trash){}
 private static final Map<String,String> SORT=Map.of(
  "recent","modified_at desc","newest","submitted_on desc nulls last","oldest","submitted_on asc nulls last",
  "company","lower(company),lower(title)","deadline","deadline asc nulls last",
  "followUp","follow_up asc nulls last","salary","salary_max desc nulls last",
  "priority","case priority when 'High' then 0 when 'Medium' then 1 when 'Low' then 2 else 3 end");
 private static String term(String s){
  if(s.length()>200)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  return "%"+s.strip().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
 }
 record Query(String where,List<Object> args,String order){}
 static Query query(UUID user,Filters f){
  var args=new ArrayList<Object>();args.add(user);
  String where=Boolean.TRUE.equals(f.trash)?" and deleted_at>?":" and deleted_at is null";
  if(Boolean.TRUE.equals(f.trash))args.add(OffsetDateTime.now(ZoneOffset.UTC).minusDays(30));
  if(f.q!=null&&!f.q.isBlank()){
   String pattern=term(f.q);
   var search=new StringJoiner(" or "," and (",")");
   for(String col:List.of("company","title","location","required_skills","tags","reference_code","recruiter_name","application_source","notes")){
    search.add("lower("+col+") like ? escape '!'");args.add(pattern);
   }
   where+=search;
  }
  if(f.status!=null&&!f.status.isBlank()){where+=" and status=?";args.add(f.status);}
  if(f.priority!=null&&!f.priority.isBlank()){where+=" and priority=?";args.add(f.priority);}
  if(f.workMode!=null&&!f.workMode.isBlank()){where+=" and work_mode=?";args.add(f.workMode);}
  if(f.source!=null&&!f.source.isBlank()){where+=" and lower(application_source) like ? escape '!'";args.add(term(f.source));}
  if(f.from!=null){where+=" and submitted_on>=?";args.add(f.from);}
  if(f.to!=null){where+=" and submitted_on<=?";args.add(f.to);}
  String order=SORT.get(Objects.requireNonNullElse(f.sort,"recent"));
  if(order==null||f.from!=null&&f.to!=null&&f.from.isAfter(f.to))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  return new Query(where,args," order by "+order+",id");
 }

 @GetMapping("/applications")
 ResponseEntity<List<Map<String,Object>>> list(Principal p,@ModelAttribute Filters filters,
    @RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="50") int limit){
  if(offset<0||limit<1||limit>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var q=query(owner(p,false).id,filters);
  var params=new ArrayList<>(q.args);
  params.add(limit);params.add(offset);
  var rows=db.queryForList(SELECT+q.where+q.order+" limit ? offset ?",params.toArray());
  // A short first page already contains every result. Empty later pages still need a count.
  long count=offset==0&&rows.size()<limit?rows.size():
   db.queryForObject("select count(*) from applications where user_id=?"+q.where,Long.class,q.args.toArray());
  return ResponseEntity.ok().header("X-Total-Count",String.valueOf(count)).body(rows);
 }

 @GetMapping("/applications/{id}")
 Map<String,Object> get(Principal p,@PathVariable UUID id){return find(owner(p,false).id,id);}
 private Map<String,Object> find(UUID user,UUID id){
  return db.queryForList(SELECT+" and id=? and deleted_at is null",user,id).stream().findFirst()
    .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
 }
 @GetMapping("/applications/{id}/history")
 List<Map<String,Object>> timeline(Principal p,@PathVariable UUID id){
  UUID user=owner(p,false).id;find(user,id);
  return db.queryForList("""
   select event,status,revision,changed_at,previous_status,changed_fields
   from application_history where user_id=? and application_id=?
   union all select n.body,h.status,h.revision,n.created_at,null,null from notices n
   join application_history h on h.application_id=n.application_id and h.user_id=n.user_id
    and h.revision=(select max(x.revision) from application_history x where x.application_id=n.application_id
     and x.user_id=n.user_id and x.changed_at<=n.created_at)
   where n.user_id=? and n.application_id=? order by changed_at desc,revision desc
   """,user,id,user,id);
 }
 @GetMapping("/resume-versions")
 List<String> versions(Principal p){
  return db.queryForList("select label from resume_versions where user_id=? order by created_at desc",String.class,owner(p,false).id);
 }

 static class Conflict extends RuntimeException {
  Conflict(String code){super(code);}
 }
 @ExceptionHandler(Conflict.class) @ResponseStatus(HttpStatus.CONFLICT)
 Map<String,String> conflict(Conflict e){return Map.of("code",e.getMessage());}
 @ExceptionHandler(DuplicateKeyException.class) @ResponseStatus(HttpStatus.CONFLICT)
 Map<String,String> duplicate(){return Map.of("code","DUPLICATE_REFERENCE");}

 String duplicate(UUID user,Map<String,Object> row,UUID excluded){
  String suffix=excluded==null?"":" and id<>?";
  var args=new ArrayList<Object>(List.of(user,row.get("companyName"),row.get("jobTitle")));
  if(excluded!=null)args.add(excluded);
  if(row.get("reference")!=null){
   var ref=new ArrayList<>(args);ref.set(2,row.get("reference"));
   if(db.queryForObject("select count(*) from applications where user_id=? and lower(company)=lower(?) and reference_code=?"+suffix,
       Integer.class,ref.toArray())>0)return "DUPLICATE_REFERENCE";
  }
  return db.queryForObject("select count(*) from applications where user_id=? and lower(company)=lower(?) and lower(title)=lower(?) and deleted_at is null"+suffix,
     Integer.class,args.toArray())>0?"SIMILAR_ROLE":null;
 }
 private void version(UUID user,Object label){
  if(label!=null&&db.queryForObject("select count(*) from resume_versions where user_id=? and label=?",Integer.class,user,label)==0)
   db.update("insert into resume_versions(user_id,label) values(?,?)",user,label);
 }

 @PostMapping("/applications") @Transactional @ResponseStatus(HttpStatus.CREATED)
 Map<String,Object> add(Principal p,@Valid @RequestBody ApplicationEntry input,@RequestParam(defaultValue="false") boolean confirmDuplicate){
  var u=owner(p,true);
  var row=input.values(u.today,u.currency);
  String issue=duplicate(u.id,row,null);
  if(issue!=null&&(!confirmDuplicate||!issue.equals("SIMILAR_ROLE")))throw new Conflict(issue);
  return find(u.id,insert(u.id,row,"CREATED"));
 }
 UUID insert(UUID user,Map<String,Object> row,String event){
  UUID id=UUID.randomUUID();
  version(user,row.get("resumeVersion"));
  var args=new ArrayList<Object>(List.of(id,user));args.addAll(row.values());
  db.update("insert into applications(id,user_id,"+String.join(",",COLUMNS)+") values(?,?"+",?".repeat(COLUMNS.length)+")",args.toArray());
  history(user,id,event,null,null);
  return id;
 }

 @PutMapping("/applications/{id}") @Transactional
 Map<String,Object> update(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision,
     @Valid @RequestBody ApplicationEntry input,@RequestParam(defaultValue="false") boolean confirmDuplicate){
  var u=owner(p,true);
  var old=find(u.id,id);
  if(!old.get("revision").equals(revision))throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  var row=input.values(u.today,u.currency);
  if(input.submittedOn()==null&&old.get("submittedOn")!=null)row.put("submittedOn",old.get("submittedOn"));
  var changed=new StringJoiner(", ");
  for(String field:FIELDS){
   if(!Objects.toString(old.get(field),"").equals(Objects.toString(row.get(field),"")))changed.add(field);
  }
  boolean renamed=!old.get("companyName").equals(row.get("companyName"))||!old.get("jobTitle").equals(row.get("jobTitle"));
  String issue=duplicate(u.id,row,id);
  if(issue!=null&&(issue.equals("DUPLICATE_REFERENCE")||renamed&&!confirmDuplicate))throw new Conflict(issue);
  version(u.id,row.get("resumeVersion"));
  var args=new ArrayList<>(row.values());Collections.addAll(args,u.id,id,revision);
  if(db.update("update applications set "+WRITE+",revision=revision+1,modified_at=current_timestamp where user_id=? and id=? and revision=? and deleted_at is null",
     args.toArray())!=1)throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  history(u.id,id,"UPDATED",old.get("status").toString(),changed.toString());
  return find(u.id,id);
 }

 @DeleteMapping("/applications/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void remove(Principal p,@PathVariable UUID id,@RequestHeader(value="If-Match",required=false) Integer revision){
  UUID user=owner(p,true).id;
  var old=find(user,id);
  if(revision!=null&&!revision.equals(old.get("revision")))throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  db.update("update applications set deleted_at=current_timestamp,modified_at=current_timestamp,revision=revision+1 where user_id=? and id=?",user,id);
  history(user,id,"DELETED",null,null);
 }
 @PostMapping("/trash/{id}/restore") @Transactional
 Map<String,Object> restore(Principal p,@PathVariable UUID id){
  UUID user=owner(p,true).id;
  if(db.update("update applications set deleted_at=null,modified_at=current_timestamp,revision=revision+1 where user_id=? and id=? and deleted_at>?",
      user,id,OffsetDateTime.now(ZoneOffset.UTC).minusDays(30))!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  history(user,id,"RESTORED",null,null);
  return find(user,id);
 }

 @Scheduled(fixedDelayString="PT1H",initialDelayString="PT1M") @Transactional
 public void purgeExpired(){
  var cutoff=OffsetDateTime.now(ZoneOffset.UTC).minusDays(30);
  db.update("delete from applications where deleted_at<=?",cutoff);
  db.update("delete from import_receipts where created_at<=?",cutoff);
 }
}
