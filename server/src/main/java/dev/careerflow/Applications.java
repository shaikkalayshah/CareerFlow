package dev.careerflow;

import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class Applications {
 private final JdbcTemplate db;
 Applications(JdbcTemplate db){this.db=db;}
 private static final Set<String> STATES=Set.of("Saved","Applied","Under Review","Shortlisted","Assessment","Interview","HR Discussion","Offer Received","Offer Accepted","Joined","Rejected","Withdrawn","On Hold","Offer Declined","No Response");
 record Entry(@NotBlank @Size(max=160) String companyName,@NotBlank @Size(max=180) String jobTitle,
   @NotBlank String status,@Size(max=120) String reference,LocalDate submittedOn,
   @Size(max=160) String location,@Size(max=5000) String notes){
  void validate(){
   if(!STATES.contains(status)||(!status.equals("Saved")&&submittedOn==null))
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }
  String code(){return reference==null||reference.isBlank()?null:reference.trim().toUpperCase(Locale.ROOT);}
 }
 private UUID owner(Principal p){return db.queryForObject("select id from users where email=?",UUID.class,p.getName());}
 private void history(UUID user,UUID id,String event){
  db.update("insert into application_history(user_id,application_id,revision,status,event) select user_id,id,revision,status,? from applications where user_id=? and id=?",event,user,id);
 }
 private static final String SELECT="""
  select id,sample,company as "companyName",title as "jobTitle",status,reference_code as "reference",
  submitted_on as "submittedOn",location,notes,revision from applications where user_id=?
  """;
 @GetMapping("/applications")
 List<Map<String,Object>> list(Principal p,@RequestParam(defaultValue="") String q,
  @RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="50") int limit,
  @RequestParam(defaultValue="false") boolean trash){
  if(offset<0||limit<1||limit>100||q.length()>200)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String term="%"+q.toLowerCase(Locale.ROOT)+"%";
  String scope=trash?"deleted_at > ?":"deleted_at is null";
  List<Object> args=new ArrayList<>();args.add(owner(p));
  if(trash)args.add(OffsetDateTime.now().minusDays(30));
  Collections.addAll(args,term,term,limit,offset);
  return db.queryForList(SELECT+" and "+scope+" and (lower(company) like ? or lower(title) like ?) order by modified_at desc,id limit ? offset ?",args.toArray());
 }
 @GetMapping("/applications/{id}")
 Map<String,Object> get(Principal p,@PathVariable UUID id){
  return db.queryForList(SELECT+" and id=? and deleted_at is null",owner(p),id).stream().findFirst()
   .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
 }
 @GetMapping("/applications/{id}/history")
 List<Map<String,Object>> timeline(Principal p,@PathVariable UUID id){
  get(p,id);
  return db.queryForList("select event,status,revision,changed_at from application_history where user_id=? and application_id=? order by revision",owner(p),id);
 }
 @PostMapping("/applications") @Transactional @ResponseStatus(HttpStatus.CREATED)
 Map<String,Object> add(Principal p,@Valid @RequestBody Entry e,@RequestParam(defaultValue="false") boolean confirmDuplicate){
  e.validate(); UUID user=owner(p),id=UUID.randomUUID();
  if(!confirmDuplicate&&db.queryForObject("select count(*) from applications where user_id=? and lower(company)=lower(?) and lower(title)=lower(?) and deleted_at is null",Integer.class,user,e.companyName.trim(),e.jobTitle.trim())>0)
   throw new ResponseStatusException(HttpStatus.CONFLICT);
  db.update("insert into applications(id,user_id,company,title,status,reference_code,submitted_on,location,notes) values(?,?,?,?,?,?,?,?,?)",id,user,e.companyName.trim(),e.jobTitle.trim(),e.status,e.code(),e.submittedOn,e.location,e.notes);
  history(user,id,"CREATED");return get(p,id);
 }
 @PutMapping("/applications/{id}") @Transactional
 Map<String,Object> update(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision,@Valid @RequestBody Entry e){
  e.validate();UUID user=owner(p);get(p,id);
  if(db.update("update applications set company=?, title=?,status=?,reference_code=?,submitted_on=?,location=?,notes=?,revision=revision+1,modified_at=current_timestamp where user_id=? and id=? and revision=? and deleted_at is null",e.companyName.trim(),e.jobTitle.trim(),e.status,e.code(),e.submittedOn,e.location,e.notes,user,id,revision)!=1)throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED);
  history(user,id,"UPDATED");return get(p,id);
 }
 @DeleteMapping("/applications/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void remove(Principal p,@PathVariable UUID id){
  UUID user=owner(p);
  if(db.update("update applications set deleted_at=current_timestamp,revision=revision+1 where user_id=? and id=? and deleted_at is null",user,id)!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  history(user,id,"DELETED");
 }
 @PostMapping("/trash/{id}/restore") @Transactional
 Map<String,Object> restore(Principal p,@PathVariable UUID id){
  UUID user=owner(p);
  if(db.update("update applications set deleted_at=null,revision=revision+1 where user_id=? and id=? and deleted_at>?",user,id,OffsetDateTime.now().minusDays(30))!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  history(user,id,"RESTORED");return get(p,id);
 }
 @ExceptionHandler(DuplicateKeyException.class) @ResponseStatus(HttpStatus.CONFLICT)
 void duplicate(){}
}
