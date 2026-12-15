package dev.careerflow;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Uses only the operator's dedicated Gmail sender credentials, never a user's login. */
final class GmailSender {
 private static final Pattern ADDRESS=Pattern.compile("[A-Za-z0-9._%+'-]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}");
 private final String sender,id,secret,refresh;
 private final HttpClient http;
 private final ObjectMapper json;

 GmailSender(Environment env,HttpClient http,ObjectMapper json){
  this.http=http;
  this.json=json;
  sender=env.getProperty("GMAIL_SENDER_EMAIL","").strip();
  id=env.getProperty("GMAIL_CLIENT_ID","").strip();
  secret=env.getProperty("GMAIL_CLIENT_SECRET","").strip();
  refresh=env.getProperty("GMAIL_REFRESH_TOKEN","").strip();
 }

 boolean ready(){
  return ADDRESS.matcher(sender).matches() && !id.isBlank() && !secret.isBlank() && !refresh.isBlank();
 }

 String message(String recipient,String subject,String text){
  if(!ADDRESS.matcher(recipient).matches() || !ADDRESS.matcher(sender).matches() ||
     subject.contains("\r") || subject.contains("\n"))throw new IllegalArgumentException("Invalid email header");
  String mime="From: CareerFlow <"+sender+">\r\nTo: "+recipient+"\r\nSubject: "+subject+
    "\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+text.replace("\n","\r\n");
  return json.writeValueAsString(Map.of("raw",Base64.getUrlEncoder().withoutPadding().encodeToString(mime.getBytes(UTF_8))));
 }

 // Never propagate provider response text, credentials or request details into logs.
 static final class Failure extends IOException {
  private Failure(String reason){super(reason);}
 }

 private String accessToken(HttpRequest request)throws IOException,InterruptedException{
  HttpResponse<String> response;
  try{
   response=http.send(request,HttpResponse.BodyHandlers.ofString());
  }catch(HttpTimeoutException ex){throw new Failure("Gmail authorization timeout");}
   catch(IOException ex){throw new Failure("Gmail authorization connection failed");}
  int status=response.statusCode();
  String token="";
  String error="";
  try{
   var result=json.readTree(response.body());
   if(status==200)token=result.path("access_token").asText("");
   else error=result.path("error").asText("");
  }catch(RuntimeException ignored){ /* No raw response in the failure. */ }
  if(status!=200){
   String reason=switch(error){
    case "invalid_client" -> "invalid_client (check GMAIL_CLIENT_ID and GMAIL_CLIENT_SECRET)";
    case "invalid_grant" -> "invalid_grant (renew GMAIL_REFRESH_TOKEN with the same mail client)";
    case "unauthorized_client" -> "unauthorized_client";
    case "invalid_scope" -> "invalid_scope";
    default -> "request rejected";
   };
   throw new Failure("Gmail authorization HTTP "+status+" "+reason);
  }
  if(token.isBlank())throw new Failure("Gmail authorization missing access token");
  return token;
 }

 int post(String payload)throws IOException,InterruptedException{
  if(!ready())throw new IOException("Sender unavailable");
  String form="grant_type=refresh_token&client_id="+URLEncoder.encode(id,UTF_8)+
    "&client_secret="+URLEncoder.encode(secret,UTF_8)+"&refresh_token="+URLEncoder.encode(refresh,UTF_8);
  var request=HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/token"))
    .timeout(Duration.ofSeconds(20)).header("Content-Type","application/x-www-form-urlencoded")
    .POST(HttpRequest.BodyPublishers.ofString(form)).build();
  String token=accessToken(request);
  var send=HttpRequest.newBuilder(URI.create("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
    .timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","application/json")
    .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
  try{
   return http.send(send,HttpResponse.BodyHandlers.discarding()).statusCode();
  }catch(HttpTimeoutException ex){throw new Failure("Gmail send timeout, delivery uncertain");}
   catch(IOException ex){throw new Failure("Gmail send connection failed, delivery uncertain");}
 }
}
