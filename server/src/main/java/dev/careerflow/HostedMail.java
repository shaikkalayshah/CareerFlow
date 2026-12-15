package dev.careerflow;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Component
class HostedMail {
 private static final System.Logger LOG=System.getLogger(HostedMail.class.getName());
 private final JdbcTemplate db;
 private final ApplicationEventPublisher events;
 private final ObjectMapper json;
 private final String key,sender;
 private final int limit;
 private final GmailSender gmail;
 private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
     .followRedirects(HttpClient.Redirect.NEVER).build();

 HostedMail(Environment env,JdbcTemplate db,ApplicationEventPublisher events,ObjectMapper json){
  this.db=db;this.events=events;this.json=json;
  key=env.getProperty("BREVO_API_KEY","").strip();
  sender=env.getProperty("BREVO_SENDER_EMAIL","").strip();
  String provider=env.getProperty("ACCOUNT_EMAIL_PROVIDER","brevo");
  gmail="gmail".equals(provider)?new GmailSender(env,client,json):null;
  boolean configured=gmail!=null?gmail.ready():"brevo".equals(provider) &&
      !key.isBlank() && sender.matches("[^\\s@<>]+@[^\\s@<>]+\\.[^\\s@<>]+");
  limit=env.matchesProfiles("(staging | production | prod) & !local") &&
      "true".equals(env.getProperty("ACCOUNT_EMAIL_ENABLED")) &&
      configured
      ?Math.min(250,env.getProperty("ACCOUNT_EMAIL_DAILY_LIMIT",Integer.class,200)):0;
 }

 boolean usesGmail(){return gmail!=null;}
 boolean enabled(){return limit>0;}

 // Published in the registration/reset transaction. Never persist or log a plaintext code.
 record Delivery(UUID id,String email,String purpose,String token){
  @Override public String toString(){return "Account mail "+id;}
 }

 void enqueue(String email,String purpose,String token){
  if(!enabled())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
  var user=db.queryForObject("select id from users where email=?",UUID.class,email);
  db.queryForObject("select id from account_mail_budget where id=1 for update",Integer.class);
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  db.update("delete from account_mail_usage where reserved_at<?",now.minusDays(1));
  if(db.queryForObject("select count(*) from account_mail_usage",Integer.class)>=limit ||
     db.queryForObject("select count(*) from account_mail_usage where user_id=?",Integer.class,user)>=10)
   throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  var id=UUID.randomUUID();
  db.update("insert into account_mail_usage values(?,?,?,'queued')",id,user,now);
  events.publishEvent(new Delivery(id,email,purpose,token));
 }

 @TransactionalEventListener
 public void committed(Delivery item){
  Thread.startVirtualThread(()->{
   try{
    boolean current=db.queryForObject("""
      select count(*) from verification_tokens v join users u on u.id=v.user_id
      where v.digest=? and u.email=? and v.expires_at>current_timestamp
      """,Integer.class,AccountAccess.digest(item.token),item.email)==1;
    String state=current?(send(item)?"accepted":"failed"):"obsolete";
    db.update("update account_mail_usage set state=? where id=?",state,item.id);
   }catch(RuntimeException ex){LOG.log(System.Logger.Level.ERROR,"Account delivery worker failed");}
  });
 }

 String body(Delivery item){
  boolean reset="RESET".equals(item.purpose);
  String action=reset?"Reset your CareerFlow password":"Verify your CareerFlow email";
  String content=action+"\n\nPaste this code in CareerFlow within "+(reset?"15 minutes":"24 hours")+
      ":\n\n"+item.token+"\n\nKeep this code private. If you did not request it, ignore this email.";
  if(usesGmail())return gmail.message(item.email,action,content);
  return json.writeValueAsString(Map.of("sender",Map.of("name","CareerFlow","email",sender),
    "to",List.of(Map.of("email",item.email)),"subject",action,"textContent",content));
 }

 int post(String payload)throws IOException,InterruptedException{
  if(usesGmail())return gmail.post(payload);
  var request=HttpRequest.newBuilder(URI.create("https://api.brevo.com/v3/smtp/email"))
    .timeout(Duration.ofSeconds(10)).header("api-key",key).header("Content-Type","application/json")
    .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
  return client.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
 }

 boolean send(Delivery item){
  try{
   int status=post(body(item));
   if(status==(usesGmail()?200:201)){
    LOG.log(System.Logger.Level.INFO,"Account mail accepted by provider");
    return true;
   }
   LOG.log(System.Logger.Level.WARNING,"Account mail rejected, HTTP "+status);
  }catch(InterruptedException ex){Thread.currentThread().interrupt();}
   catch(GmailSender.Failure ex){LOG.log(System.Logger.Level.WARNING,"Account mail: "+ex.getMessage());}
   catch(IllegalArgumentException ex){LOG.log(System.Logger.Level.WARNING,"Account mail: invalid address or request format");}
   catch(IOException|RuntimeException ex){LOG.log(System.Logger.Level.WARNING,"Account mail delivery unavailable");}
  // A timeout can occur after acceptance. Only user-requested resends create fresh codes.
  return false;
 }
}
