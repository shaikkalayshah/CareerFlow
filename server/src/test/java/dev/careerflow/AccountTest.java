package dev.careerflow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
 "CAREERFLOW_MFA_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
 "APP_ORIGIN=https://careerflow.example.test",
 "GITHUB_CLIENT_ID=test","GITHUB_CLIENT_SECRET=fixture",
 "GOOGLE_CLIENT_ID=test","GOOGLE_CLIENT_SECRET=fixture",
 "LINKEDIN_CLIENT_ID=test","LINKEDIN_CLIENT_SECRET=fixture","spring.datasource.url=${TEST_JDBC:jdbc:h2:mem:account;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}","spring.datasource.username=${TEST_USER:sa}","spring.datasource.password="})
@AutoConfigureMockMvc
class AccountTest {
 @Autowired MockMvc http;
 @Autowired LoginThrottle throttle;
 @org.junit.jupiter.api.BeforeEach
 void isolateRateWindows(){
  // MockMvc shares the same client address across independent tests.
  ((java.util.Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(throttle,"windows")).clear();
 }
 @org.springframework.test.context.bean.override.mockito.MockitoBean AccountMail mail;
 @Autowired org.springframework.jdbc.core.JdbcTemplate db;
 String token(String email,String purpose){
  var token=org.mockito.ArgumentCaptor.forClass(String.class);
  org.mockito.Mockito.verify(mail).deliver(org.mockito.ArgumentMatchers.eq(email),org.mockito.ArgumentMatchers.eq(purpose),token.capture());
  return token.getValue();
 }
 void send(String action,String body,int status) throws Exception {
  http.perform(post("/api/v1/auth/"+action).with(csrf()).contentType("application/json").content(body)).andExpect(status().is(status));
 }
 void verify(String email) throws Exception {
  String body=json.writeValueAsString(java.util.Map.of("token",token(email,"VERIFY")));
  send("verify",body,204);
  send("verify",body,400);
 }
 MockHttpSession login(String email,String password,int expected) throws Exception {
  return (MockHttpSession)http.perform(post("/api/v1/auth/login").with(csrf()).param("email",email).param("password",password))
   .andExpect(status().is(expected)).andReturn().getRequest().getSession(false);
 }
 @Test void recoveryRevokesSessions() throws Exception {
  String email="recover@example.test", password="sample-password-21";
  String address=json.writeValueAsString(java.util.Map.of("email",email));
  send("register",json.writeValueAsString(java.util.Map.of("name","Ria","email",email,"password",password)),201);
  login(email,password,401);
  send("resend",address,202);
  verify(email);
  var one=login(email,password,204);
  var two=login(email,password,204);
  var response=http.perform(get("/api/v1/sessions").session(two)).andExpect(jsonPath("$.length()").value(2))
    .andExpect(jsonPath("$[0].currentSession").value(true)).andReturn();
  String id=json.readTree(response.getResponse().getContentAsString()).get(1).get("id").asText();
  http.perform(delete("/api/v1/sessions/"+id).session(two).with(csrf())).andExpect(status().isNoContent());
  http.perform(get("/api/v1/me").session(one)).andExpect(status().isUnauthorized());
  send("forgot",address,202);
  send("forgot",address,202);
  send("forgot",json.writeValueAsString(java.util.Map.of("email","unknown@example.test")),202);
  String code=token(email,"RESET");
  send("verify",json.writeValueAsString(java.util.Map.of("token",code)),400);
  String body=json.writeValueAsString(java.util.Map.of("token",code,"password","new-sample-password"));
  send("reset",body,204);
  send("reset",body,400);
  http.perform(get("/api/v1/me").session(two)).andExpect(status().isUnauthorized());
  login(email,password,401);
  var current=login(email,"new-sample-password",204);
  db.update("update sessions set expires_at=? where digest=?",java.time.OffsetDateTime.now().minusMinutes(1),AccountAccess.digest(current.getId()));
  http.perform(get("/api/v1/me").session(current)).andExpect(status().isUnauthorized());
 }
 @Test void expiredVerification() throws Exception {
  String email="expired@example.test";
  send("register",json.writeValueAsString(java.util.Map.of("name","Kai","email",email,"password","sample-password-22")),201);
  String code=token(email,"VERIFY");
  db.update("update verification_tokens set expires_at=? where digest=?",java.time.OffsetDateTime.now().minusMinutes(1),AccountAccess.digest(code));
  send("verify",json.writeValueAsString(java.util.Map.of("token",code)),400);
 }
 @Autowired com.fasterxml.jackson.databind.ObjectMapper json;
 @Test void anonymous() throws Exception {http.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());}
 @Test void forbidMissingCsrf() throws Exception {http.perform(post("/api/v1/auth/register")).andExpect(status().isForbidden());}
 @Test
 @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
 void rejectedSecretsArePrivate(org.springframework.boot.test.system.CapturedOutput output) throws Exception {
  String body=json.writeValueAsString(java.util.Map.of("token","invalid-test-code","password","short-test"));
  http.perform(post("/api/v1/auth/reset").with(csrf()).contentType("application/json").content(body))
    .andExpect(status().isBadRequest()).andExpect(content().json("{\"code\":\"INVALID_INPUT\"}",true));
  org.junit.jupiter.api.Assertions.assertFalse(output.getAll().contains("invalid-test-code"));
  org.junit.jupiter.api.Assertions.assertFalse(output.getAll().contains("short-test"));
 }
 @Test void invalidSignup() throws Exception {http.perform(post("/api/v1/auth/register").with(csrf()).contentType("application/json").content("{}")).andExpect(status().isBadRequest());}
 @Test void twoAccounts() throws Exception {
  String path="";
  for(String name:new String[]{"Mira","Dev"}){
   String email=name.toLowerCase()+"@example.test";
   String body="{\"email\":\""+email+"\",\"name\":\""+name+"\",\"password\":\"fictional-pass-998\"}";
   for(int expected:new int[]{201,409})http.perform(post("/api/v1/auth/register").with(csrf()).contentType("application/json").content(body)).andExpect(status().is(expected));
   verify(email);
   http.perform(post("/api/v1/auth/login").with(csrf()).param("email",email).param("password","wrong")).andExpect(status().isUnauthorized());
   var session=(MockHttpSession)http.perform(post("/api/v1/auth/login").with(csrf()).param("email",email).param("password","fictional-pass-998")).andExpect(status().isNoContent()).andReturn().getRequest().getSession();
   http.perform(get("/api/v1/me").session(session).param("email","mira@example.test")).andExpect(jsonPath("$.name").value(name)).andExpect(jsonPath("$.password_hash").doesNotExist());
   http.perform(put("/api/v1/me").session(session).with(csrf()).contentType("application/json").content("""
    {"name":"Graduate","skills":"SQL","preferredRole":"Engineer","weeklyGoal":8,"currency":"INR","timezone":"Asia/Kolkata"}
    """)).andExpect(jsonPath("$.weeklyGoal").value(8)).andExpect(jsonPath("$.onboarded").value(true));
   if(name.equals("Mira")){
    String entry="""
     {"companyName":"Cedar","jobTitle":"Engineer","status":"Applied","submittedOn":"2026-12-01"}
     """;
    var response=http.perform(post("/api/v1/applications").session(session).with(csrf()).contentType("application/json").content(entry)).andExpect(status().isCreated()).andReturn();
    path="/api/v1/applications/"+json.readTree(response.getResponse().getContentAsString()).get("id").asText();
    http.perform(post("/api/v1/applications").session(session).with(csrf()).contentType("application/json").content(entry)).andExpect(status().isConflict());
    http.perform(put(path).session(session).with(csrf()).header("If-Match","1").contentType("application/json").content(entry.replace("Applied","Interview"))).andExpect(jsonPath("$.revision").value(2));
    http.perform(put(path).session(session).with(csrf()).header("If-Match","1").contentType("application/json").content(entry)).andExpect(status().isPreconditionFailed());
    http.perform(delete(path).session(session).with(csrf())).andExpect(status().isNoContent());
    http.perform(get(path).session(session)).andExpect(status().isNotFound());
    http.perform(post(path.replace("applications","trash")+"/restore").session(session).with(csrf())).andExpect(status().isOk());
    http.perform(get(path+"/history").session(session)).andExpect(jsonPath("$.length()").value(4));
   }else{
    http.perform(get(path).session(session)).andExpect(status().isNotFound());
    http.perform(delete(path).session(session).with(csrf())).andExpect(status().isNotFound());
    http.perform(get("/api/v1/applications").session(session)).andExpect(jsonPath("$.length()").value(0));
   }
   http.perform(post("/api/v1/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
  }
 }

 @Test void oauthRedirectsAndState() throws Exception {
  for(String provider:java.util.List.of("google","github","linkedin")){
   var result=http.perform(get("/oauth2/authorization/"+provider)).andExpect(status().is3xxRedirection()).andReturn();
   var location=java.net.URLDecoder.decode(result.getResponse().getRedirectedUrl(),java.nio.charset.StandardCharsets.UTF_8);
   org.junit.jupiter.api.Assertions.assertTrue(location.contains("state=")&&location.contains("code_challenge=")
      &&location.contains("code_challenge_method=S256")&&location.contains("https://careerflow.example.test/login/oauth2/code/"+provider),provider);
   http.perform(get("/login/oauth2/code/"+provider).session((MockHttpSession)result.getRequest().getSession())
     .param("code","unused").param("state","invalid-state")).andExpect(redirectedUrl("/#provider-error"));
  }
 }
 @Test void throttleResets(){
  var limit=new LoginThrottle();
  for(int i=0;i<8;i++)org.junit.jupiter.api.Assertions.assertTrue(limit.allow("email",8,0));
  org.junit.jupiter.api.Assertions.assertFalse(limit.allow("email",8,59999));
  org.junit.jupiter.api.Assertions.assertTrue(limit.allow("email",8,60000));
 }
 @Test void rfc6238Vector(){
  org.junit.jupiter.api.Assertions.assertEquals("287082",FactorService.totp("12345678901234567890".getBytes(java.nio.charset.StandardCharsets.US_ASCII),1));
 }
 private org.springframework.test.web.servlet.MvcResult securePost(MockHttpSession session,String path,String key,String value,int expected) throws Exception {
  return http.perform(post("/api/v1/"+path).session(session).with(csrf()).contentType("application/json")
    .content(json.writeValueAsString(java.util.Map.of(key,value)))).andExpect(status().is(expected)).andReturn();
 }
 @Test void secondFactorRequired() throws Exception {
  String email="secure@example.test",password="sample-password-2026";
  send("register",json.writeValueAsString(java.util.Map.of("name","Test","email",email,"password",password)),201);
  verify(email);
  var signed=login(email,password,204);
  securePost(signed,"security/enroll","password","incorrect",401);
  var response=securePost(signed,"security/enroll","password",password,200);
  String key=json.readTree(response.getResponse().getContentAsString()).get("key").asText();
  byte[] secret=new org.apache.commons.codec.binary.Base32().decode(key);
  long step=java.time.Instant.now().getEpochSecond()/30;
  String first=FactorService.totp(secret,step);
  var confirmation=securePost(signed,"security/confirm","code",first,200);
  String backup=json.readTree(confirmation.getResponse().getContentAsString()).get(0).asText();
  var pending=(MockHttpSession)http.perform(post("/api/v1/auth/login").with(csrf()).param("email",email)
    .param("password",password).param("remember","true")).andExpect(status().isAccepted())
    .andExpect(cookie().doesNotExist("JSESSIONID")).andExpect(cookie().doesNotExist("CF_DEVICE"))
    .andReturn().getRequest().getSession(false);
  http.perform(get("/api/v1/me").session(pending)).andExpect(status().isUnauthorized());
  securePost(pending,"sessions/challenge","code",first,401);
  var complete=securePost(pending,"sessions/challenge","code",FactorService.totp(secret,step+1),204);
  org.junit.jupiter.api.Assertions.assertEquals(604800,complete.getResponse().getCookie("JSESSIONID").getMaxAge());
  securePost(pending,"security/export","password",password,401);
  var proof=java.util.Map.of("password",password,"code",json.readTree(confirmation.getResponse().getContentAsString()).get(1).asText());
  http.perform(post("/api/v1/security/export").with(csrf()).session(pending).contentType("application/json")
    .content(json.writeValueAsString(proof))).andExpect(status().isOk()).andExpect(jsonPath("$.twoFactor[0].secret").doesNotExist());
  http.perform(get("/api/v1/me").session(pending)).andExpect(status().isOk());
  securePost(login(email,password,202),"sessions/challenge","code",backup,204);
  securePost(login(email,password,202),"sessions/challenge","code",backup,401);
  var expired=login(email,password,202);
  db.update("update sessions set expires_at=? where digest=?",java.time.OffsetDateTime.now().minusSeconds(10),AccountAccess.digest(expired.getId()));
  securePost(expired,"sessions/challenge","code",backup,401);
 }

 @Autowired SocialLogin social;

 @Test void disabledWhenUnconfigured(){
  var env=new org.springframework.mock.env.MockEnvironment();
  org.junit.jupiter.api.Assertions.assertTrue(new SocialLogin(env,null,db).providers().isEmpty());
  org.junit.jupiter.api.Assertions.assertFalse(new FactorService(db,"").configured());
 }
 @Test void loginThrottleResponse() throws Exception {
  for(int i=0;i<9;i++){
   var result=http.perform(post("/api/v1/auth/login").with(csrf())
     .with(r->{r.setRemoteAddr("192.0.2.17");return r;})
     .param("email","limit@example.test").param("password","invalid"));
   result.andExpect(status().is(i<8?401:429));
   if(i==8)result.andExpect(header().string("Retry-After","60"));
  }
 }

 @Test void linkAndSignInByProviderId() throws Exception {
  String email="linked@example.test",password="sample-password-2026";
  send("register",json.writeValueAsString(java.util.Map.of("name","Link","email",email,"password",password)),201);
  verify(email);
  var signed=login(email,password,204);
  securePost(signed,"security/link/github","password",password,204);
  var authorities=java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("OAUTH2_USER"));
  var principal=new org.springframework.security.oauth2.core.user.DefaultOAuth2User(authorities,java.util.Map.of("id",123456,"email","unrelated@example.test"),"id");
  var identity=new org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken(principal,authorities,"github");
  var request=new org.springframework.mock.web.MockHttpServletRequest();
  request.setSession(signed);
  var response=new org.springframework.mock.web.MockHttpServletResponse();
  social.success(request,response,identity);
  org.junit.jupiter.api.Assertions.assertEquals("/#linked",response.getRedirectedUrl());
  var browser=new org.springframework.mock.web.MockHttpServletRequest();
  var next=new org.springframework.mock.web.MockHttpServletResponse();
  try{
   social.success(browser,next,identity);
   org.junit.jupiter.api.Assertions.assertEquals("/",next.getRedirectedUrl());
  }finally{org.springframework.security.core.context.SecurityContextHolder.clearContext();}
  var session=(MockHttpSession)browser.getSession();
  http.perform(get("/api/v1/me").session(session)).andExpect(jsonPath("$.email").value(email));
  securePost(session,"security/unlink/github","password",password,204);
  var rejected=new org.springframework.mock.web.MockHttpServletResponse();
  social.success(new org.springframework.mock.web.MockHttpServletRequest(),rejected,identity);
  org.junit.jupiter.api.Assertions.assertEquals("/#provider-error",rejected.getRedirectedUrl());
 }

 private static final String EXAMPLE_PASSWORD="example-pilot-2026";
 private MockHttpSession member(String email) throws Exception {
  send("register",json.writeValueAsString(java.util.Map.of("email",email,"password",EXAMPLE_PASSWORD,"name","Sky")),201);
  verify(email);
  return login(email,EXAMPLE_PASSWORD,204);
 }

 @Test void profileUpdatesAndValidation() throws Exception {
  var session=member("profile@example.test");
  String input="""
   {"name":"Sky","skills":"Java, React","preferredRole":"Developer","weeklyGoal":7,
   "timezone":"Asia/Kolkata","currency":"INR","theme":"dark","phone":"+91 0000000000",
   "expectedSalary":620000,"github":"https://github.com/example","preferredLocations":"Hyderabad",
   "education":"Computer Science","experience":"Internship","employmentStatus":"Student"}
   """;
  http.perform(put("/api/v1/me").with(csrf()).session(session).contentType("application/json").content(input))
    .andExpect(status().isOk()).andExpect(jsonPath("$.theme").value("dark"));
  http.perform(get("/api/v1/me").session(session)).andExpect(jsonPath("$.expectedSalary").value(620000))
    .andExpect(jsonPath("$.preferredLocations").value("Hyderabad"));
  for(String bad:java.util.List.of(input.replace("github.com","github.com.example.org"),input.replace("620000","-1"),
    input.replace("dark","invalid"),input.replace("Asia/Kolkata","invalid"),input.replace("\"phone\"","\"photo\""))){
   http.perform(put("/api/v1/me").with(csrf()).session(session).contentType("application/json").content(bad))
    .andExpect(status().isBadRequest());
  }
 }

 @Test void boundedPrivatePhoto() throws Exception {
  var pixels=new java.awt.image.BufferedImage(32,32,java.awt.image.BufferedImage.TYPE_INT_RGB);
  var out=new java.io.ByteArrayOutputStream();
  javax.imageio.ImageIO.write(pixels,"png",out);
  String data="data:image/png;base64,"+java.util.Base64.getEncoder().encodeToString(out.toByteArray());
  org.junit.jupiter.api.Assertions.assertTrue(ProfileController.photo(data).startsWith("data:image/png;base64,"));
  org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,
    ()->ProfileController.photo("data:image/png;base64,YWJj"));
 }

 @Test void deviceWarningsAndRememberedSessions() throws Exception {
  String email="device@example.test";
  var original=member(email);
  var second=http.perform(post("/api/v1/auth/login").with(csrf()).param("email",email).param("password",EXAMPLE_PASSWORD).param("remember","true"))
    .andExpect(status().isNoContent()).andExpect(cookie().maxAge("JSESSIONID",604800))
    .andExpect(cookie().httpOnly("JSESSIONID",true)).andExpect(cookie().secure("JSESSIONID",true)).andReturn();
  var device=second.getResponse().getCookie("CF_DEVICE");
  http.perform(post("/api/v1/auth/login").with(csrf()).cookie(device).param("email",email).param("password",EXAMPLE_PASSWORD))
    .andExpect(status().isNoContent()).andExpect(cookie().doesNotExist("JSESSIONID"));
  var list=http.perform(get("/api/v1/me/alerts").session(original)).andExpect(jsonPath("$.length()").value(1)).andReturn();
  var id=json.readTree(list.getResponse().getContentAsString()).get(0).get("id").asText();
  String path="/api/v1/me/alerts/"+id+"/read";
  var other=member("otherdevice@example.test");
  http.perform(post(path).with(csrf()).session(other)).andExpect(status().isNotFound());
  http.perform(post(path).with(csrf()).session(original)).andExpect(status().isNoContent());
  http.perform(get("/api/v1/me/alerts").session(original)).andExpect(jsonPath("$.length()").value(0));
 }

 @Test void exportAndEraseOnlyOwnAccount() throws Exception {
  String email="deletion@example.test";
  var owner=member(email);
  var second=login(email,EXAMPLE_PASSWORD,204);
  var other=member("unrelated@example.test");
  for(var session:java.util.List.of(owner,owner,other))
   http.perform(post("/api/v1/me/samples").with(csrf()).session(session)).andExpect(status().isNoContent());
  http.perform(delete("/api/v1/me/samples").with(csrf()).session(other)).andExpect(status().isNoContent());
  http.perform(get("/api/v1/applications").session(other)).andExpect(jsonPath("$.length()").value(0));
  securePost(owner,"security/export","password","bad",401);
  var result=securePost(owner,"security/export","password",EXAMPLE_PASSWORD,200);
  var body=result.getResponse().getContentAsString();
  for(String forbidden:java.util.List.of("unrelated@example.test","password_hash","digest","fingerprint",EXAMPLE_PASSWORD))
   org.junit.jupiter.api.Assertions.assertFalse(body.contains(forbidden));
  org.junit.jupiter.api.Assertions.assertEquals(3,json.readTree(body).get("applications").size());
  securePost(owner,"security/delete","password",EXAMPLE_PASSWORD,400);
  var id=db.queryForObject("select id from users where email=?",java.util.UUID.class,email);
  http.perform(post("/api/v1/security/delete").with(csrf()).session(owner).contentType("application/json")
   .content(json.writeValueAsString(java.util.Map.of("password",EXAMPLE_PASSWORD,"confirmation","DELETE")))).andExpect(status().isNoContent());
  for(String table:java.util.List.of("profiles","sessions","applications","application_history","login_alerts","login_devices"))
   org.junit.jupiter.api.Assertions.assertEquals(0,db.queryForObject("select count(*) from "+table+" where user_id=?",Integer.class,id));
  http.perform(get("/api/v1/me").session(second)).andExpect(status().isUnauthorized());
  http.perform(get("/api/v1/me").session(other)).andExpect(status().isOk());
 }
}
