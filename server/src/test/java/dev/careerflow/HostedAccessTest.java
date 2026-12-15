package dev.careerflow;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.*;
import org.springframework.security.oauth2.core.oidc.user.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.profiles.active=staging","ACCOUNT_EMAIL_ENABLED=true",
 "BREVO_SENDER_EMAIL=sender@example.test","BREVO_API_KEY=fixture","ACCOUNT_EMAIL_DAILY_LIMIT=2",
 "APP_ORIGIN=https://careerflow.example.test","GOOGLE_CLIENT_ID=test","GOOGLE_CLIENT_SECRET=fixture",
 "spring.datasource.url=${TEST_JDBC:jdbc:h2:mem:hosted;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
 "spring.datasource.username=${TEST_USER:sa}","spring.datasource.password="})
@AutoConfigureMockMvc
class HostedAccessTest {
 @Autowired MockMvc http;
 @Autowired ObjectMapper json;
 @Autowired SocialLogin social;
 @MockitoSpyBean HostedMail mail;
 private void submit(String path,Map<String,String> data,int status)throws Exception{
  http.perform(post("/api/v1/auth/"+path).with(csrf()).contentType("application/json")
    .content(json.writeValueAsString(data))).andExpect(status().is(status));
 }
 private String code(BlockingQueue<String> messages)throws Exception{
  var message=messages.poll(8,TimeUnit.SECONDS);
  assertNotNull(message);
  var matcher=Pattern.compile("[a-zA-Z0-9_-]{43}").matcher(json.readTree(message).get("textContent").asText());
  assertTrue(matcher.find());
  return matcher.group();
 }
 @Test void hostedAccountLifecycle()throws Exception{
  var messages=new LinkedBlockingQueue<String>();
  doAnswer(call->{messages.add((String)call.getArgument(0));return 201;}).when(mail).post(anyString());
  http.perform(get("/api/v1/auth/register")).andExpect(jsonPath("$.email").value(true));
  String email="hosted-person@example.test";
  submit("register",Map.of("email",email,"password","example-password-one","name","Test"),201);
  submit("verify",Map.of("token",code(messages)),204);
  submit("forgot",Map.of("email",email),202);
  submit("reset",Map.of("token",code(messages),"password","example-password-two"),204);
  var session=(MockHttpSession)http.perform(post("/api/v1/auth/login").with(csrf())
    .param("email",email).param("password","example-password-two")).andExpect(status().isNoContent())
    .andReturn().getRequest().getSession(false);
  http.perform(get("/api/v1/dashboard").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.submitted").value(0));
  submit("register",Map.of("email","over-budget@example.test","password","sample-password-two","name","Test"),429);
 }

 private MockHttpServletRequest google(String sub,boolean verified,String expected)throws Exception{
  var now=Instant.now();
  var id=new OidcIdToken("fixture",now,now.plusSeconds(90),Map.of("sub",sub,"email","oidc-user@example.test",
    "hd","example.test","email_verified",verified,"name","Example"));
  var user=new DefaultOidcUser(java.util.List.of(new OidcUserAuthority(id)),id);
  var request=new MockHttpServletRequest();
  var response=new MockHttpServletResponse();
  try{social.success(request,response,new OAuth2AuthenticationToken(user,user.getAuthorities(),"google"));}
  finally{SecurityContextHolder.clearContext();}
  assertEquals(expected,response.getRedirectedUrl());
  return request;
 }
 @Test void verifiedGoogleSignupAndReturnWithoutEmailMerging()throws Exception{
  google("unverified",false,"/#provider-error");
  google("subject-1",true,"/");
  var returning=google("subject-1",true,"/");
  http.perform(get("/api/v1/me").session((MockHttpSession)returning.getSession()))
    .andExpect(jsonPath("$.email").value("oidc-user@example.test"));
  google("different-subject",true,"/#provider-error");
 }
}
