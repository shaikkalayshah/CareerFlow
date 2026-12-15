package dev.careerflow;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class HostedMailTest {
 @Test void onlyExplicitHostedConfigurationEnablesDelivery(){
  var env=new MockEnvironment().withProperty("BREVO_API_KEY","fixture").withProperty("BREVO_SENDER_EMAIL","sender@example.test");
  env.setActiveProfiles("staging");
  assertFalse(new HostedMail(env,null,null,null).enabled());
  env.setProperty("ACCOUNT_EMAIL_ENABLED","true");
  assertTrue(new HostedMail(env,null,null,null).enabled());
  env.setActiveProfiles("local","staging");
  assertFalse(new HostedMail(env,null,null,null).enabled());
 }
 @Test void templatesAndProviderFailure(){
  var json=new ObjectMapper();
  var env=new MockEnvironment().withProperty("BREVO_SENDER_EMAIL","sender@example.test");
  var fake=new HostedMail(env,null,null,json){
   int calls;
   @Override int post(String body){return ++calls==1?201:401;}
  };
  var verify=new HostedMail.Delivery(UUID.randomUUID(),"member@example.test","VERIFY","sample-code");
  var reset=new HostedMail.Delivery(UUID.randomUUID(),"member@example.test","RESET","reset-code");
  assertTrue(fake.body(verify).contains("24 hours"));
  assertTrue(fake.body(reset).contains("15 minutes"));
  assertFalse(reset.toString().contains("reset-code"));
  assertTrue(fake.send(verify));
  assertFalse(fake.send(reset));
 }
}
