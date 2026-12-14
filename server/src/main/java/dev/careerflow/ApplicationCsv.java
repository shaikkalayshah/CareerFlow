package dev.careerflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Validator;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.Principal;
import java.util.*;
import org.apache.commons.csv.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static dev.careerflow.ApplicationEntry.*;

@RestController
@RequestMapping("/api/v1/applications")
class ApplicationCsv {
 private final JdbcTemplate db;
 private final Applications applications;
 private final ObjectMapper mapper;
 private final Validator validator;
 ApplicationCsv(JdbcTemplate db,Applications applications,ObjectMapper mapper,Validator validator){
  this.db=db;this.applications=applications;this.mapper=mapper;this.validator=validator;
 }
 private static boolean risky(String s){
  String v=s.stripLeading();
  return !v.isEmpty()&&"=+-@'＋－＠＝".indexOf(v.charAt(0))>=0||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n");
 }
 static String safe(Object value){
  String s=Objects.toString(value,"");
  return risky(s)?"'"+s:s;
 }

 @GetMapping("/export") @Transactional(readOnly=true)
 void export(Principal p,@ModelAttribute Applications.Filters filters,HttpServletResponse response)throws IOException{
  var query=Applications.query(applications.owner(p,false).id(),filters);
  response.setContentType("text/csv;charset=UTF-8");
  response.setHeader("Content-Disposition","attachment; filename=careerflow-applications.csv");
  response.setHeader("Cache-Control","no-store");
  try(var csv=new CSVPrinter(response.getWriter(),CSVFormat.RFC4180.builder().setQuoteMode(QuoteMode.ALL).get())){
   csv.printRecord((Object[])FIELDS);
   db.query(connection->{
    var statement=connection.prepareStatement(SELECT+query.where()+" and sample=false"+query.order());
    statement.setFetchSize(100);
    int i=1;
    for(Object v:query.args())statement.setObject(i++,v);
    return statement;
   },(RowCallbackHandler)row->{
    try{
     for(String key:FIELDS)csv.print(safe(row.getObject(key)));
     csv.println();
    }catch(IOException ex){throw new UncheckedIOException(ex);}
   });
  }
 }

 record Report(int rows,int imported,List<String> errors,List<String> warnings){}
 private Report error(String message){return new Report(0,0,List.of(message),List.of());}

 @PostMapping(value="/import",consumes="multipart/form-data") @Transactional
 Report upload(Principal p,@RequestParam MultipartFile file,@RequestParam(defaultValue="true") boolean dryRun,
    @RequestParam(defaultValue="false") boolean confirmDuplicate,@RequestHeader(value="Idempotency-Key",required=false) UUID request){
  if(!dryRun&&request==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  if(file.isEmpty()||file.getSize()>1048576)return error("Choose a nonempty UTF-8 CSV up to 1 MB.");
  var u=applications.owner(p,!dryRun);
  String text;
  try{text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();}
  catch(IOException ex){return error("The file must contain UTF-8 text.");}
  if(text.indexOf(0)>=0)return error("The file contains invalid characters.");
  String digest=AccountAccess.digest(text);
  if(!dryRun){
   var receipt=db.queryForList("select digest,imported from import_receipts where user_id=? and request_id=?",u.id(),request);
   if(!receipt.isEmpty()){
    if(!digest.equals(receipt.getFirst().get("digest")))throw new ResponseStatusException(HttpStatus.CONFLICT);
    int n=(int)receipt.getFirst().get("imported");
    return new Report(n,n,List.of(),List.of());
   }
  }
  var errors=new ArrayList<String>();var warnings=new ArrayList<String>();
  var refs=new HashSet<String>();var roles=new HashSet<String>();
  var parsed=new ArrayList<Map<String,Object>>();
  int count=0;
  CSVFormat format=CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true)
    .setIgnoreEmptyLines(true).setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW).get();
  try(var csv=CSVParser.parse(text.startsWith("\uFEFF")?text.substring(1):text,format)){
   var keys=csv.getHeaderNames();
   if(!keys.containsAll(List.of("companyName","jobTitle","status"))||!Arrays.asList(FIELDS).containsAll(keys))
    return error("Use companyName, jobTitle and status plus optional columns from a CareerFlow export.");
   for(CSVRecord record:csv){
    if(++count>500)return error("Import at most 500 rows per file.");
    String prefix="Record "+count+" · ";
    if(!record.isConsistent()){errors.add(prefix+"Column count differs from the header.");continue;}
    Map<String,String> raw=record.toMap();
    raw.replaceAll((k,v)->v.isBlank()?null:v.startsWith("'")&&risky(v.substring(1))?v.substring(1):v);
    ApplicationEntry entry;
    try{entry=mapper.convertValue(raw,ApplicationEntry.class);}
    catch(IllegalArgumentException ex){errors.add(prefix+"Check numbers and dates (YYYY-MM-DD).");continue;}
    var violations=validator.validate(entry);
    if(!violations.isEmpty()){errors.add(prefix+"Check "+violations.iterator().next().getPropertyPath()+".");continue;}
    if(entry.issue(u.today())!=null){errors.add(prefix+entry.issue(u.today()));continue;}
    var row=entry.values(u.today(),u.currency());
    String base=row.get("companyName").toString().toLowerCase(Locale.ROOT)+"\u0001";
    String issue=applications.duplicate(u.id(),row,null);
    if("DUPLICATE_REFERENCE".equals(issue)||row.get("reference")!=null&&!refs.add(base+row.get("reference"))){
     errors.add(prefix+"Duplicate company and reference ID.");continue;
    }
    if(!roles.add(base+row.get("jobTitle").toString().toLowerCase(Locale.ROOT))||issue!=null)
     warnings.add(prefix+"A similar company and role already exist.");
    parsed.add(row);
   }
  }catch(IOException|UncheckedIOException|IllegalArgumentException e){return error("Check the CSV header, commas and quotation marks.");}
  if(count==0)return error("Add at least one application below the header.");
  if(dryRun||!errors.isEmpty()||!warnings.isEmpty()&&!confirmDuplicate)return new Report(count,0,errors,warnings);
  for(var row:parsed)applications.insert(u.id(),row,"IMPORTED");
  db.update("insert into import_receipts(user_id,request_id,digest,imported) values(?,?,?,?)",u.id(),request,digest,count);
  return new Report(count,count,errors,warnings);
 }
}
