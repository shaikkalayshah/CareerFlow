package dev.careerflow;

import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GmailSenderTest {
 private final ObjectMapper json=new ObjectMapper();
 private MockEnvironment config(){
  var env=new MockEnvironment().withProperty("ACCOUNT_EMAIL_PROVIDER","gmail")
   .withProperty("ACCOUNT_EMAIL_ENABLED","true").withProperty("GMAIL_SENDER_EMAIL","sender@example.test")
   .withProperty("GMAIL_CLIENT_ID","fixture").withProperty("GMAIL_CLIENT_SECRET","fixture")
   .withProperty("GMAIL_REFRESH_TOKEN","example");
  env.setActiveProfiles("staging");
  return env;
 }
 @Test void noImplicitFallback(){
  var env=config();
  assertTrue(new HostedMail(env,null,null,json).enabled());
  env.setProperty("GMAIL_REFRESH_TOKEN","");
  env.setProperty("BREVO_API_KEY","fixture");
  env.setProperty("BREVO_SENDER_EMAIL","sender@example.test");
  assertFalse(new HostedMail(env,null,null,json).enabled());
  env.setProperty("ACCOUNT_EMAIL_PROVIDER","typo");
  assertFalse(new HostedMail(env,null,null,json).enabled());
 }
 @Test void onlyOneRecipientAndCorrectTemplate(){
  var mail=new HostedMail(config(),null,null,json);
  var reset=new HostedMail.Delivery(UUID.randomUUID(),"member+test@example.test","RESET","fixture-code");
  String raw=json.readTree(mail.body(reset)).get("raw").asText();
  String message=new String(Base64.getUrlDecoder().decode(raw),UTF_8);
  assertTrue(message.contains("To: member+test@example.test\r\nSubject: Reset"));
  assertTrue(message.contains("15 minutes"));
  assertTrue(message.contains("fixture-code"));
  var invalid=new HostedMail.Delivery(UUID.randomUUID(),"bad@example.test\r\nBcc: other@example.test","VERIFY","code");
  assertThrows(IllegalArgumentException.class,()->mail.body(invalid));
 }
 @Test void exchangeThenSendAndStopOnRevocation()throws Exception{
  var http=mock(HttpClient.class);
  var grant=mock(HttpResponse.class);
  var sent=mock(HttpResponse.class);
  when(grant.statusCode()).thenReturn(200,400);
  when(grant.body()).thenReturn("{\"access_token\":\"test-only\"}");
  when(sent.statusCode()).thenReturn(200);
  doReturn(grant,sent,grant).when(http).send(any(HttpRequest.class),any());
  var gmail=new GmailSender(config(),http,json);
  assertEquals(200,gmail.post("{}"));
  assertThrows(java.io.IOException.class,()->gmail.post("{}"));
  var requests=ArgumentCaptor.forClass(HttpRequest.class);
  verify(http,times(3)).send(requests.capture(),any());
  var calls=requests.getAllValues();
  assertEquals("oauth2.googleapis.com",calls.get(0).uri().getHost());
  assertEquals("gmail.googleapis.com",calls.get(1).uri().getHost());
  assertEquals("Bearer test-only",calls.get(1).headers().firstValue("Authorization").orElseThrow());
  assertEquals(calls.get(0).uri(),calls.get(2).uri());
 }
 @Test void authorizationErrorsAreSafeAndNeverSend()throws Exception{
  for(String error:List.of("invalid_client","invalid_grant","private-value")){
   var http=mock(HttpClient.class);
   var grant=mock(HttpResponse.class);
   when(grant.statusCode()).thenReturn(400);
   when(grant.body()).thenReturn(json.writeValueAsString(Map.of("error",error,"error_description","private-value")));
   doReturn(grant).when(http).send(any(HttpRequest.class),any());
   var gmail=new GmailSender(config(),http,json);
   var failure=assertThrows(GmailSender.Failure.class,()->gmail.post("{}"));
   assertFalse(failure.getMessage().contains("private-value"));
   assertTrue(failure.getMessage().contains(error.startsWith("invalid_")?error:"request rejected"));
   verify(http,times(1)).send(any(HttpRequest.class),any());
  }
 }
 @Test void ambiguousSendTimeoutIsNeverReplayed()throws Exception{
  var http=mock(HttpClient.class);
  var grant=mock(HttpResponse.class);
  when(grant.statusCode()).thenReturn(200);
  when(grant.body()).thenReturn("{\"access_token\":\"test-only\"}");
  doReturn(grant).doThrow(new HttpTimeoutException("private-value")).when(http).send(any(HttpRequest.class),any());
  var gmail=new GmailSender(config(),http,json);
  var failure=assertThrows(GmailSender.Failure.class,()->gmail.post("{}"));
  assertEquals("Gmail send timeout, delivery uncertain",failure.getMessage());
  verify(http,times(2)).send(any(HttpRequest.class),any());
 }
}
