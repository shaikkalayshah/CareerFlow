package dev.careerflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.security.Principal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.*;

@RestController
@RequestMapping("/api/v1/resumes")
class Resumes {
 private final Applications applications;
 private final JdbcTemplate db;
 private final int limit;
 Resumes(Applications applications,JdbcTemplate db,@Value("${RESUME_LIMIT:20}") int limit){
  this.applications=applications;this.db=db;this.limit=Math.clamp(limit,1,20);
 }
 private static final String META="""
  select f.id,f.label,f.collection_name as "collection",f.version_number as "version",
  f.created_at as "createdAt",f.file_size as "size",f.pages,
  (case when length(f.extracted_text)>0 then true else false end) as "readable",
  (select count(*) from applications a where a.user_id=f.user_id and a.resume_version=f.label) as "links"
  from resume_files f where f.user_id=?
  """;
 private static org.springframework.web.server.ResponseStatusException fail(HttpStatus status){
  return new org.springframework.web.server.ResponseStatusException(status);
 }
 @GetMapping
 Map<String,Object> list(Principal p){
  return Map.of("limit",Operations.cap(db,"resumes",limit),"items",db.queryForList(META+" order by f.created_at desc",applications.owner(p,false).id()));
 }
 @PostMapping(consumes="multipart/form-data") @ResponseStatus(HttpStatus.CREATED) @Transactional
 Map<String,Object> upload(Principal p,@RequestParam String collection,@RequestParam String label,@RequestParam MultipartFile file)throws IOException{
  if(file.getSize()>ResumePdf.MAX_BYTES)throw fail(HttpStatus.PAYLOAD_TOO_LARGE);
  if(!Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT).endsWith(".pdf")||
    !"application/pdf".equalsIgnoreCase(file.getContentType()))throw ResumePdf.invalid();
  return store(p,collection,label,file.getBytes());
 }
 @PostMapping("/build") @ResponseStatus(HttpStatus.CREATED) @Transactional
 Map<String,Object> build(Principal p,@Valid @RequestBody ResumeBuilder.Draft draft){
  return store(p,draft.collection(),draft.label(),ResumeBuilder.build(draft));
 }
 private Map<String,Object> store(Principal p,String collection,String label,byte[] bytes){
  collection=collection.strip();label=label.strip();
  if(collection.isBlank()||label.isBlank()||collection.length()>80||label.length()>120||
    (label+collection).codePoints().anyMatch(Character::isISOControl))throw fail(HttpStatus.BAD_REQUEST);
  var pdf=ResumePdf.validate(bytes);
  var owner=applications.owner(p,true).id();
  if(db.queryForObject("select count(*) from resume_files where user_id=?",Integer.class,owner)>=Operations.cap(db,"resumes",limit))
    throw fail(HttpStatus.INSUFFICIENT_STORAGE);
  if(db.queryForObject("select count(*) from resume_files where user_id=? and label=?",Integer.class,owner,label)>0)
   throw fail(HttpStatus.CONFLICT);
  if(db.queryForObject("select count(*) from resume_versions where user_id=? and label=?",Integer.class,owner,label)==0)
   db.update("insert into resume_versions(user_id,label) values(?,?)",owner,label);
  if(db.update("update resume_series set last_version=last_version+1 where user_id=? and collection_name=?",owner,collection)==0)
   db.update("insert into resume_series(user_id,collection_name,last_version) values(?,?,1)",owner,collection);
  UUID id=UUID.randomUUID();
  db.update("""
   insert into resume_files(id,user_id,label,collection_name,version_number,file_size,pages,pdf_bytes,extracted_text)
   select ?,user_id,?,collection_name,last_version,?,?,?,? from resume_series where user_id=? and collection_name=?
   """,id,label,bytes.length,pdf.pages(),bytes,pdf.text(),owner,collection);
  return db.queryForMap(META+" and f.id=?",owner,id);
 }
 private byte[] data(Principal p,UUID id){
  return db.query("select pdf_bytes from resume_files where user_id=? and id=?",(r,n)->r.getBytes(1),
    applications.owner(p,false).id(),id).stream().findFirst().orElseThrow(()->fail(HttpStatus.NOT_FOUND));
 }
 @GetMapping("/{id}/file")
 ResponseEntity<byte[]> download(Principal p,@PathVariable UUID id){
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
   .header("Content-Disposition","attachment; filename=resume-"+id+".pdf")
   .header("Content-Security-Policy","sandbox").body(data(p,id));
 }
 @GetMapping("/{id}/pages/{page}")
 ResponseEntity<byte[]> preview(Principal p,@PathVariable UUID id,@PathVariable int page){
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG)
    .body(ResumePdf.page(data(p,id),page));
 }
 @DeleteMapping("/{id}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void delete(Principal p,@PathVariable UUID id){
  var owner=applications.owner(p,true).id();
  String label=db.queryForList("select label from resume_files where user_id=? and id=?",String.class,owner,id)
   .stream().findFirst().orElseThrow(()->fail(HttpStatus.NOT_FOUND));
  if(db.queryForObject("select count(*) from applications where user_id=? and resume_version=?",Integer.class,owner,label)>0)
   throw fail(HttpStatus.CONFLICT);
  db.update("delete from resume_versions where user_id=? and label=?",owner,label);
 }
 record Keywords(@Size(max=4000) String keywords){}
 record Alignment(List<String> matched,List<String> missing,Double score,boolean readable){}
 private static String normalized(String s){
  return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+"," ").strip();
 }
 @PostMapping("/{id}/match")
 Alignment match(Principal p,@PathVariable UUID id,@Valid @RequestBody Keywords request){
  var raw=db.queryForList("select extracted_text from resume_files where user_id=? and id=?",String.class,applications.owner(p,false).id(),id)
    .stream().findFirst().orElseThrow(()->fail(HttpStatus.NOT_FOUND));
  return compare(raw,request.keywords);
 }
 static Alignment compare(String raw,String input){
  var text=normalized(raw);
  var terms=new LinkedHashMap<String,String>();
  for(String part:Objects.toString(input,"").split("[,;\\r\\n]")){
   if(part.isBlank())continue;
   if(part.length()>120)throw fail(HttpStatus.BAD_REQUEST);
   terms.putIfAbsent(normalized(part),part.strip());
  }
  if(terms.size()>100)throw fail(HttpStatus.BAD_REQUEST);
  var yes=new ArrayList<String>();var no=new ArrayList<String>();
  if(!text.isEmpty())terms.forEach((key,label)->{
   var regex="(?<![\\p{L}\\p{N}_])"+Pattern.quote(key)+"(?![\\p{L}\\p{N}_+#])";
   (Pattern.compile(regex).matcher(text).find()?yes:no).add(label);
  });
  return new Alignment(yes,no,terms.isEmpty()||text.isEmpty()?null:Math.round(1000.0*yes.size()/terms.size())/10.0,!text.isEmpty());
 }
}
