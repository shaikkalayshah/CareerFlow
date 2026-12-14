package dev.careerflow;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.math.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class JobFeed {
 @org.springframework.beans.factory.annotation.Autowired private ApiMetrics metrics;
 static final String LIVE="Jobicy", DEMO="Fictional";
 private final JdbcTemplate db;
 private final TransactionTemplate tx;
 private final ObjectMapper json;
 final boolean enabled,demo;
 volatile String state;
 volatile Instant lastSync;
 private Instant retryAfter=Instant.EPOCH;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
 JobFeed(JdbcTemplate db,TransactionTemplate tx,ObjectMapper json,
         @Value("${JOBICY_ENABLED:false}") boolean enabled,@Value("${JOBS_DEMO:false}") boolean demo){
  if(enabled&&demo)throw new IllegalArgumentException("Choose one job feed");
  this.db=db;this.tx=tx;this.json=json;this.enabled=enabled;this.demo=demo;
  state=demo?"Fictional listings":enabled?"Refreshing":"Feed disabled";
 }
 String source(){return demo?DEMO:LIVE;}
 @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
 void samples(){
  if(!demo)return;
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  var rows=new ArrayList<Listing>();
  String[][] data={
   {"Cedar Lantern","Backend Developer","Hyderabad, India","Full-Time","Entry-Level","Java, Spring Boot, SQL","650000"},
   {"Maple Current","Frontend Intern","India","Internship","Entry-Level","React, CSS, JavaScript","300000"},
   {"Acorn Trails","Cloud Engineer","Anywhere","Contract","Senior","AWS, Docker, Kubernetes","1600000"},
   {"Moonlit Paper","Data Analyst","Bengaluru, India","Full-Time","Junior","Python, SQL, Excel","780000"},
   {"Mint Fjord","Java Developer","Pune, India","Full-Time","Junior","Java, REST, Git","850000"}
  };
  for(int n=0;n<data.length;n++){
   var d=data[n];
   rows.add(new Listing("demo-"+n,DEMO,d[0],d[1],d[2],d[3],d[4],"Fictional remote role for practice. Skills include "+d[5]+".",d[5],
    null,null,new BigDecimal(d[6]),"INR",now.minusHours(n),now.plusDays(7)));
  }
  replace(DEMO,rows);
 }
 @Scheduled(initialDelay=5000,fixedDelay=3600000)
 void refresh(){
  if(!enabled||Instant.now().isBefore(retryAfter))return;
  try{
   var request=HttpRequest.newBuilder(URI.create("https://jobicy.com/api/jobs?count=100"))
    .timeout(Duration.ofSeconds(20)).header("Accept","application/json").GET().build();
   metrics.feedCalls.increment();
   var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());
   try(var stream=response.body()){
    if(response.statusCode()==429){
     retryAfter=retry(response.headers().firstValue("Retry-After").orElse("3600"));
     state="Refresh delayed";return;
    }
    if(response.statusCode()!=200)throw new IOException();
    byte[] bytes=stream.readNBytes(4000001);
    if(bytes.length>4000000)throw new IOException();
    ingest(json.readTree(bytes));
   }
  }catch(InterruptedException e){Thread.currentThread().interrupt();state="Refresh interrupted";}
  catch(IOException|RuntimeException e){state="Refresh failed";}
 }
 static Instant retry(String value){
  try{return Instant.now().plusSeconds(Long.parseLong(value));}
  catch(RuntimeException e){
   try{return ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();}
   catch(RuntimeException ignored){return Instant.now().plusSeconds(3600);}
  }
 }
 record Listing(String id,String source,String company,String title,String location,String type,String level,
  String description,String skills,String url,BigDecimal min,BigDecimal max,String currency,OffsetDateTime published,OffsetDateTime expires){}
 private static String clean(JsonNode j,String field,int size){
  String text=Jsoup.parseBodyFragment(j.path(field).asText("")).text().strip();
  return text.length()>size?text.substring(0,Character.isHighSurrogate(text.charAt(size-1))?size-1:size):text;
 }
 private static BigDecimal amount(JsonNode node){
  if(!node.isNumber())return null;
  BigDecimal n=node.decimalValue();
  return n.signum()>0&&n.scale()<=2&&n.precision()-n.scale()<=13?n:null;
 }
 static Listing parse(JsonNode j){
  String id=j.path("id").asText(),url=j.path("url").asText();
  if(!id.matches("[0-9]{1,20}")||!url.startsWith("https://jobicy.com/jobs/")||url.length()>2000)throw new IllegalArgumentException();
  URI.create(url);
  var title=clean(j,"jobTitle",240);var company=clean(j,"companyName",200);
  if(title.isEmpty()||company.isEmpty())throw new IllegalArgumentException();
  var description=clean(j,"jobDescription",24000);
  if(description.isEmpty())description=clean(j,"jobExcerpt",3000);
  var types=new StringJoiner(", ");
  if(j.path("jobType").isArray())for(var t:j.path("jobType"))types.add(Jsoup.parseBodyFragment(t.asText()).text());
  String currency=j.path("salaryCurrency").asText("");
  boolean annual="yearly".equalsIgnoreCase(j.path("salaryPeriod").asText())&&currency.matches("[A-Z]{3}");
  var min=annual?amount(j.path("salaryMin")):null;
  var max=annual?amount(j.path("salaryMax")):null;
  if(min!=null&&max!=null&&max.compareTo(min)<0){min=null;max=null;}
  return new Listing("jobicy-"+id,LIVE,company,title,clean(j,"jobGeo",600),types.length()>120?"":types.toString(),
   clean(j,"jobLevel",120),description,JobMatch.skills(title+" "+description),url,min,max,min==null&&max==null?null:currency,
   OffsetDateTime.parse(j.path("pubDate").asText()),j.hasNonNull("expiryDate")?OffsetDateTime.parse(j.get("expiryDate").asText()):null);
 }
 void ingest(JsonNode root){
  JsonNode jobs=root.path("jobs");
  if(!jobs.isArray()||jobs.size()>100||jobs.size()!=root.path("jobCount").asInt(-1))throw new IllegalArgumentException();
  var ids=new HashSet<String>();var urls=new HashSet<String>();var roles=new HashSet<String>();
  var rows=new ArrayList<Listing>();
  for(var j:jobs){
   Listing r;
   try{r=parse(j);}catch(IllegalArgumentException|DateTimeException e){continue;}
   String role=String.join("|",r.company,r.title,r.location,r.type).toLowerCase(Locale.ROOT);
   if(ids.add(r.id)&&urls.add(r.url)&&roles.add(role))rows.add(r);
  }
  if(!jobs.isEmpty()&&rows.isEmpty())throw new IllegalArgumentException();
  replace(LIVE,rows);
 }
 void replace(String source,List<Listing> rows){
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  tx.executeWithoutResult(status->{
   db.update("update job_listings set valid_until=? where source=? and valid_until>?",now,source,now);
   for(var r:rows){
    var values=new Object[]{r.source,r.company,r.title,r.location,r.type,r.level,r.description,r.skills,r.url,
      r.min,r.max,r.currency,r.published,r.expires,now,now.plusHours(24),r.id};
    if(db.update("""
     update job_listings set source=?,company=?,title=?,location=?,employment_type=?,experience_level=?,description=?,skills=?,
     url=?,salary_min=?,salary_max=?,currency=?,published_at=?,expires_at=?,refreshed_at=?,valid_until=? where id=?
     """,values)==0)
     db.update("""
      insert into job_listings(source,company,title,location,employment_type,experience_level,description,skills,url,
      salary_min,salary_max,currency,published_at,expires_at,refreshed_at,valid_until,id) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
      """,values);
   }
   db.update("""
    delete from job_listings where source=? and hidden=false and valid_until<? and not exists(select 1 from saved_jobs where job_id=job_listings.id)
    and not exists(select 1 from job_reports where job_id=job_listings.id)
    """,source,now.minusDays(1));
  });
  lastSync=now.toInstant();state=source.equals(DEMO)?"Fictional listings":"Updated";
 }
}
