package dev.careerflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.*;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class Offers {
 private final Applications apps;
 private final JdbcTemplate db;
 Offers(Applications apps,JdbcTemplate db){this.apps=apps;this.db=db;}
 private static final String MONEY="INR|USD|EUR|GBP";
 private static final Map<String,Integer> DEFAULTS=Map.of("pay",25,"growth",20,"balance",15,"location",10,
  "reputation",5,"benefits",10,"security",5,"role",10);
 record Offer(@NotBlank @Size(max=160) String company,@NotBlank @Size(max=180) String title,
  @NotNull @Pattern(regexp=MONEY) String currency,
  @NotNull @Positive @Digits(integer=13,fraction=2) BigDecimal ctc,
  @NotNull @PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal base,
  @PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal bonus,
  @PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal deductions,
  @Size(max=3000) String benefits,@Size(max=160) String location,@Size(max=1000) String relocation,
  @NotNull @Pattern(regexp="Remote|Hybrid|On-site") String workMode,LocalDate deadline,UUID applicationId,
  @NotNull @Size(max=8) Map<String,@NotNull @Min(1) @Max(5) Integer> ratings){}
 record Salary(@NotNull @Pattern(regexp=MONEY) String currency,
  @NotNull @PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal base,
  @NotNull @PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal deductions){}
 record Estimate(String currency,BigDecimal annual,BigDecimal monthly){}
 record Comparison(@NotNull @Size(min=2,max=5) List<@NotNull UUID> ids){}
 record Weights(@NotNull @Size(min=8,max=8) Map<String,@NotNull @Min(0) @Max(100) Integer> weights){}
 private static ResponseStatusException fail(HttpStatus status){return new ResponseStatusException(status);}
 private static ResponseStatusException bad(){return fail(HttpStatus.BAD_REQUEST);}
 private static final String SELECT="""
   select o.id,o.company,o.title,o.currency,o.ctc,o.base_salary as "base",o.bonus,o.deductions,o.benefits,o.location,
   o.relocation,o.work_mode as "workMode",o.deadline,o.revision,l.application_id as "applicationId"
   from job_offers o left join offer_links l on l.user_id=o.user_id and l.offer_id=o.id where o.user_id=?
   """;
 @PostMapping("/salary")
 Estimate salary(@Valid @RequestBody Salary s){
  if(s.deductions.compareTo(s.base)>0)throw bad();
  var annual=s.base.subtract(s.deductions);
  return new Estimate(s.currency,annual,annual.divide(BigDecimal.valueOf(12),2,RoundingMode.HALF_UP));
 }
 static Double score(Map<String,Integer> weights,Map<String,Integer> ratings){
  long points=0,total=0;
  for(var entry:weights.entrySet()){
   int weight=entry.getValue();
   if(weight==0)continue;
   var value=ratings.get(entry.getKey());
   if(value==null)return null;
   total+=weight;points+=value*weight;
  }
  return total==0?null:Math.round(200.0*points/total)/10.0;
 }
 private Map<String,Integer> weights(UUID u){
  var result=new TreeMap<>(DEFAULTS);
  db.query("select criterion,importance from comparison_weights where user_id=?",
    (org.springframework.jdbc.core.RowCallbackHandler)r->result.put(r.getString(1),r.getInt(2)),u);
  return result;
 }
 @PutMapping("/offers/weights") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void updateWeights(Principal p,@Valid @RequestBody Weights body){
  if(!DEFAULTS.keySet().equals(body.weights.keySet())||body.weights.values().stream().allMatch(w->w==0))throw bad();
  var u=apps.owner(p,true).id();
  db.update("delete from comparison_weights where user_id=?",u);
  body.weights.forEach((k,v)->db.update("insert into comparison_weights(user_id,criterion,importance) values(?,?,?)",u,k,v));
 }
 private void enrich(UUID u,Map<String,Integer> weights,List<Map<String,Object>> rows){
  if(rows.isEmpty())return;
  var ratings=new HashMap<UUID,Map<String,Integer>>();
  var args=new ArrayList<Object>();args.add(u);
  for(var row:rows){UUID id=(UUID)row.get("id");args.add(id);ratings.put(id,new TreeMap<>());}
  db.query("select offer_id,criterion,rating from offer_ratings where user_id=? and offer_id in ("+
    String.join(",",Collections.nCopies(rows.size(),"?"))+")",
    (org.springframework.jdbc.core.RowCallbackHandler)r->ratings.get((UUID)r.getObject(1)).put(r.getString(2),r.getInt(3)),args.toArray());
  for(var row:rows){
   var personal=ratings.get(row.get("id"));
   row.put("ratings",personal);row.put("score",score(weights,personal));
   row.put("estimate",row.get("deductions")==null?null:salary(new Salary((String)row.get("currency"),
    (BigDecimal)row.get("base"),(BigDecimal)row.get("deductions"))));
  }
 }
 private Map<String,Object> one(UUID u,UUID id){
  var rows=db.queryForList(SELECT+" and o.id=?",u,id);
  if(rows.isEmpty())throw fail(HttpStatus.NOT_FOUND);
  enrich(u,weights(u),rows);
  return rows.getFirst();
 }
 @GetMapping("/offers/{id}")
 Map<String,Object> detail(Principal p,@PathVariable UUID id){return one(apps.owner(p,false).id(),id);}
 @GetMapping("/offers")
 Map<String,Object> list(Principal p,@RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="12") int limit){
  if(offset<0||limit<1||limit>50)throw bad();
  var owner=apps.owner(p,false);var u=owner.id();
  var rows=db.queryForList(SELECT+" order by o.deadline nulls last,o.modified_at desc,o.id limit ? offset ?",u,limit,offset);
  var weights=weights(u);enrich(u,weights,rows);
  return Map.of("weights",weights,"items",rows,"today",owner.today(),"total",db.queryForObject("select count(*) from job_offers where user_id=?",Long.class,u));
 }
 @PostMapping("/offers/compare") @Transactional(readOnly=true)
 Map<String,Object> compare(Principal p,@Valid @RequestBody Comparison body){
  var u=apps.owner(p,false).id();
  if(new HashSet<>(body.ids).size()!=body.ids.size())throw bad();
  var args=new ArrayList<Object>();args.add(u);args.addAll(body.ids);
  var rows=db.queryForList(SELECT+" and o.id in ("+String.join(",",Collections.nCopies(body.ids.size(),"?"))+")",args.toArray());
  if(rows.size()!=body.ids.size())throw fail(HttpStatus.NOT_FOUND);
  rows.sort(Comparator.comparingInt(r->body.ids.indexOf(r.get("id"))));
  var weights=weights(u);enrich(u,weights,rows);
  return Map.of("items",rows,"weights",weights);
 }
 @PostMapping("/offers") @Transactional @ResponseStatus(HttpStatus.CREATED)
 Map<String,Object> create(Principal p,@Valid @RequestBody Offer offer){return save(p,offer,UUID.randomUUID(),null);}
 @PutMapping("/offers/{id}") @Transactional
 Map<String,Object> edit(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision,@Valid @RequestBody Offer offer){
  return save(p,offer,id,revision);
 }
 private Map<String,Object> save(Principal p,Offer r,UUID id,Integer revision){
  if(!DEFAULTS.keySet().containsAll(r.ratings.keySet())||r.base.compareTo(r.ctc)>0||
    r.deductions!=null&&r.deductions.compareTo(r.base)>0)throw bad();
  UUID u=apps.owner(p,true).id();
  if(r.applicationId!=null&&db.queryForObject("""
   select count(*) from applications a where user_id=? and id=? and sample=false and submitted_on is not null
   and (deleted_at is null or exists(select 1 from offer_links l where l.user_id=a.user_id and l.application_id=a.id and l.offer_id=?))
   """,Integer.class,u,r.applicationId,id)!=1)throw fail(HttpStatus.NOT_FOUND);
  Object[] args={r.company.strip(),r.title.strip(),r.currency,r.ctc,r.base,r.bonus,r.deductions,r.benefits,r.location,r.relocation,r.workMode,r.deadline,u,id};
  if(revision==null){
   db.update("""
    insert into job_offers(company,title,currency,ctc,base_salary,bonus,deductions,benefits,location,relocation,work_mode,deadline,user_id,id)
    values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)
    """,args);
  }else{
   var values=new ArrayList<>(Arrays.asList(args));values.add(revision);
   if(db.update("""
    update job_offers set company=?,title=?,currency=?,ctc=?,base_salary=?,bonus=?,deductions=?,benefits=?,location=?,relocation=?,
    work_mode=?,deadline=?,revision=revision+1,modified_at=current_timestamp where user_id=? and id=? and revision=?
    """,values.toArray())==0)stale(u,id);
   db.update("delete from offer_ratings where user_id=? and offer_id=?",u,id);
   db.update("delete from offer_links where user_id=? and offer_id=?",u,id);
  }
  if(r.applicationId!=null)db.update("insert into offer_links(user_id,offer_id,application_id) values(?,?,?)",u,id,r.applicationId);
  r.ratings.forEach((key,value)->db.update("insert into offer_ratings(user_id,offer_id,criterion,rating) values(?,?,?,?)",u,id,key,value));
  return one(u,id);
 }
 private void stale(UUID u,UUID id){
  if(db.queryForObject("select count(*) from job_offers where user_id=? and id=?",Integer.class,u,id)==0)throw fail(HttpStatus.NOT_FOUND);
  throw fail(HttpStatus.PRECONDITION_FAILED);
 }
 @DeleteMapping("/offers/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void delete(Principal p,@PathVariable UUID id,@RequestHeader("If-Match") int revision){
  UUID u=apps.owner(p,true).id();
  if(db.update("delete from job_offers where user_id=? and id=? and revision=?",u,id,revision)==0)stale(u,id);
 }
}
