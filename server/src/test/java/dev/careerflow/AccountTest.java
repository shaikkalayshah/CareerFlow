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
 @Autowired Applications pipeline;
 private String application(MockHttpSession s,String body)throws Exception {
  var result=http.perform(post("/api/v1/applications").session(s).with(csrf()).contentType("application/json").content(body))
   .andExpect(status().isCreated()).andReturn();
  return json.readTree(result.getResponse().getContentAsString()).get("id").asText();
 }
 @Test void pipelineFiltersAndOwnership()throws Exception{
  var s=member("filter@example.test");
  var body="""
   {"companyName":"Cedar","jobTitle":"Java Developer","status":"Applied","reference":"x-1",
   "submittedOn":"2026-11-11","description":"Write APIs","requiredSkills":"SQL, JDBC","tags":"campus",
   "deadline":"2026-12-30","priority":"High","location":"Hyderabad","workMode":"Hybrid","resumeVersion":"Java v2",
   "salaryMin":200000,"salaryMax":450000,"source":"Referral","rating":4,"recruiterEmail":"test@example.test"}
   """;
  application(s,body);
  application(s,body.replace("Java Developer","Analyst").replace("x-1","x-2").replace("High","Low"));
  http.perform(get("/api/v1/applications").session(s).param("priority","High").param("q","jdbc")
    .param("source","ref").param("from","2026-11-01").param("sort","deadline").param("workMode","Hybrid"))
   .andExpect(status().isOk()).andExpect(header().string("X-Total-Count","1"))
   .andExpect(jsonPath("$[0].companyName").value("Cedar")).andExpect(jsonPath("$[0].currency").value("INR"))
   .andExpect(jsonPath("$[0].resumeVersion").value("Java v2"));
  http.perform(get("/api/v1/applications").session(s).param("limit","1").param("sort","priority").param("offset","1"))
   .andExpect(header().string("X-Total-Count","2")).andExpect(jsonPath("$[0].priority").value("Low"));
  http.perform(get("/api/v1/applications").session(s).param("q","%")).andExpect(jsonPath("$.length()").value(0));
  http.perform(post("/api/v1/applications").session(s).with(csrf()).param("confirmDuplicate","true")
    .contentType("application/json").content(body.replace("Cedar","cedar"))).andExpect(status().isConflict())
    .andExpect(jsonPath("$.code").value("DUPLICATE_REFERENCE"));
  for(String invalid:java.util.List.of(body.replace("450000","2"),body.replace("Write APIs","test").replace("\"description\"","\"postingUrl\""))){
   http.perform(post("/api/v1/applications").session(s).with(csrf()).contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
  }
  var other=member("filter-other@example.test");
  http.perform(get("/api/v1/resume-versions").session(other)).andExpect(jsonPath("$.length()").value(0));
 }

 @Test void dashboardCountsHistoricalMilestonesOnce()throws Exception{
  var s=member("insight@example.test");
  String body="""
   {"companyName":"North","jobTitle":"Engineer","status":"Saved"}
   """;
  application(s,body);
  http.perform(post("/api/v1/me/samples").session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get("/api/v1/dashboard").session(s)).andExpect(status().isOk())
    .andExpect(jsonPath("$.submitted").value(0)).andExpect(jsonPath("$.success").value(org.hamcrest.Matchers.nullValue()));
  String id=application(s,body.replace("Engineer","Developer").replace("Saved","Applied"));
  String draft=body.replace("Engineer","Developer");
  int revision=1;
  for(String next:java.util.List.of("Interview","HR Discussion","Interview","Offer Received","Offer Accepted","On Hold")){
   http.perform(put("/api/v1/applications/"+id).session(s).with(csrf()).header("If-Match",revision++)
    .contentType("application/json").content(draft.replace("Saved",next))).andExpect(status().isOk());
  }
  application(s,body.replace("Engineer","Designer").replace("Saved","Interview"));
  application(s,body.replace("Engineer","Analyst").replace("Saved","Rejected"));
  http.perform(get("/api/v1/dashboard").session(s)).andExpect(jsonPath("$.submitted").value(3))
   .andExpect(jsonPath("$.success").value(33.3)).andExpect(jsonPath("$.interviewRate").value(66.7))
   .andExpect(jsonPath("$.offerRate").value(50.0)).andExpect(jsonPath("$.weekly").value(3))
   .andExpect(jsonPath("$.daily[6].total").value(3)).andExpect(jsonPath("$.monthly[5].total").value(3));
  http.perform(get("/api/v1/applications/"+id+"/history").session(s))
    .andExpect(jsonPath("$[0].previous_status").value("Offer Accepted")).andExpect(jsonPath("$[0].changed_fields").value("status"));
 }

 @Test void expireTrashAndHistory()throws Exception{
  var s=member("trash@example.test");
  for(int days:new int[]{29,30}){
   var id=application(s,"{\"companyName\":\"Sky\",\"jobTitle\":\"Role"+days+"\",\"status\":\"Applied\"}");
   http.perform(delete("/api/v1/applications/"+id).session(s).with(csrf())).andExpect(status().isNoContent());
   var uuid=java.util.UUID.fromString(id);
   db.update("update applications set deleted_at=? where id=?",java.time.OffsetDateTime.now().minusDays(days),uuid);
   http.perform(post("/api/v1/trash/"+id+"/restore").session(s).with(csrf())).andExpect(status().is(days==29?200:404));
   pipeline.purgeExpired();
   if(days==30)org.junit.jupiter.api.Assertions.assertEquals(0,db.queryForObject("select count(*) from application_history where application_id=?",Integer.class,uuid));
  }
 }

 private org.springframework.test.web.servlet.ResultActions upload(MockHttpSession s,byte[] csv,String request,boolean preview)throws Exception{
  return http.perform(multipart("/api/v1/applications/import").file("file",csv).with(csrf()).session(s)
    .param("dryRun",String.valueOf(preview)).header("Idempotency-Key",request));
 }
 @Test void csvRoundTripAndAtomicity()throws Exception{
  var s=member("csv@example.test");
  String key=java.util.UUID.randomUUID().toString();
  String header="companyName,jobTitle,status,notes,recruiterPhone\r\n";
  String first="\"Sky, Labs\",Engineer,Applied,\"=SUM(2,3)\\nline two\",+919999999999\r\n".replace("\\n","\n");
  String invalid=header+first+"North,Bad,Unknown,,\r\n";
  upload(s,invalid.getBytes(),key,false).andExpect(status().isOk()).andExpect(jsonPath("$.errors.length()").value(1));
  upload(s,(header+first).getBytes(),key,true).andExpect(jsonPath("$.imported").value(0));
  http.perform(get("/api/v1/applications").session(s)).andExpect(jsonPath("$.length()").value(0));
  for(int i=0;i<2;i++)upload(s,(header+first).getBytes(),key,false).andExpect(jsonPath("$.imported").value(1));
  upload(s,invalid.getBytes(),key,false).andExpect(status().isConflict());
  var file=http.perform(get("/api/v1/applications/export").session(s)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
  org.junit.jupiter.api.Assertions.assertTrue(new String(file).contains("'=SUM"));
  var other=member("csv-other@example.test");
  upload(other,file,key,false).andExpect(jsonPath("$.imported").value(1));
  http.perform(get("/api/v1/applications").session(other)).andExpect(jsonPath("$.length()").value(1))
   .andExpect(jsonPath("$[0].companyName").value("Sky, Labs")).andExpect(jsonPath("$[0].notes").value("=SUM(2,3)\nline two"))
   .andExpect(jsonPath("$[0].recruiterPhone").value("+919999999999"));
 }
 private String roundBody(String app,String time){
  return """
   {"applicationId":"%s","kind":"Technical interview","startsAt":"%s","zone":"Asia/Kolkata",
   "duration":45,"state":"Scheduled","venue":"Room 2, East","notes":"private draft","meetingUrl":"https://example.test/meet"}
   """.formatted(app,time);
 }
 private String schedule(MockHttpSession session,String body)throws Exception{
  var res=http.perform(post("/api/v1/interviews").session(session).with(csrf()).contentType("application/json").content(body))
   .andExpect(status().isCreated()).andExpect(jsonPath("$.leads.length()").value(2)).andReturn();
  return json.readTree(res.getResponse().getContentAsString()).get("id").asText();
 }
 @Test void roundsAndCalendarArePrivate()throws Exception{
  var s=member("rounds@example.test");
  var other=member("norounds@example.test");
  String app=application(s,"{\"companyName\":\"Cedar\",\"jobTitle\":\"Developer\",\"status\":\"Applied\"}");
  String base="/api/v1/interviews";
  var body=roundBody(app,"2031-01-01T02:30");
  String path=base+"/"+schedule(s,body);
  schedule(s,body.replace("02:30","14:00"));
  http.perform(get(base).session(s).param("month","2031-01")).andExpect(jsonPath("$.length()").value(2));
  http.perform(get(base).session(other).param("applicationId",app)).andExpect(jsonPath("$.length()").value(0));
  http.perform(post(base).session(other).with(csrf()).contentType("application/json").content(body)).andExpect(status().isNotFound());
  http.perform(get(path+"/ics").session(other)).andExpect(status().isNotFound());
  http.perform(get(path+"/ics").session(s)).andExpect(status().isOk())
   .andExpect(content().string(org.hamcrest.Matchers.containsString("DTSTART:20301231T210000Z")))
   .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private draft"))));
  http.perform(post(base).session(s).with(csrf()).contentType("application/json").content(body)).andExpect(status().isConflict());
  http.perform(post(base).session(s).with(csrf()).contentType("application/json").content(body.replace("https:","javascript:"))).andExpect(status().isBadRequest());
  http.perform(put(path).session(s).with(csrf()).header("If-Match","1").contentType("application/json").content(body.replace("Scheduled","Completed")))
   .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
  http.perform(get("/api/v1/dashboard").session(s)).andExpect(jsonPath("$.interviewed").value(1));
  http.perform(delete(path).session(s).with(csrf()).header("If-Match","1")).andExpect(status().isPreconditionFailed());
  http.perform(delete(path).session(other).with(csrf()).header("If-Match","2")).andExpect(status().isNotFound());
  http.perform(delete(path).session(s).with(csrf()).header("If-Match","2")).andExpect(status().isNoContent());
 }
 @Test void dueAlertsRespectDismissalAndRecycling()throws Exception{
  var s=member("clock@example.test");
  var app=application(s,"{\"companyName\":\"Kite\",\"jobTitle\":\"Analyst\",\"status\":\"Interview\"}");
  var time=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Kolkata")).plusHours(2).withSecond(0).withNano(0);
  var body=roundBody(app,time.toString());
  var path="/api/v1/interviews/"+schedule(s,body);
  var alerts="/api/v1/interviews/reminders";
  var response=http.perform(get(alerts).session(s)).andExpect(jsonPath("$.length()").value(1)).andReturn();
  var key=json.readTree(response.getResponse().getContentAsString()).get(0).get("id").asText();
  http.perform(post(alerts+"/"+key+"/read").session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(put(path).session(s).with(csrf()).header("If-Match","1").contentType("application/json").content(body)).andExpect(status().isOk());
  http.perform(get(alerts).session(s)).andExpect(jsonPath("$.length()").value(0));
  http.perform(put(path).session(s).with(csrf()).header("If-Match","2").contentType("application/json").content(roundBody(app,time.plusHours(1).toString()))).andExpect(status().isOk());
  http.perform(get(alerts).session(s)).andExpect(jsonPath("$.length()").value(1));
  http.perform(delete("/api/v1/applications/"+app).session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(path).session(s)).andExpect(status().isNotFound());
  http.perform(get(alerts).session(s)).andExpect(jsonPath("$.length()").value(0));
  http.perform(post("/api/v1/trash/"+app+"/restore").session(s).with(csrf())).andExpect(status().isOk());
  http.perform(get(path).session(s)).andExpect(status().isOk());
 }
 private org.springframework.test.web.servlet.ResultActions pdf(MockHttpSession s,String label,byte[] bytes)throws Exception{
  var file=new org.springframework.mock.web.MockMultipartFile("file","draft.pdf","application/pdf",bytes);
  return http.perform(multipart("/api/v1/resumes").file(file).param("collection","Backend").param("label",label).session(s).with(csrf()));
 }
 @Test void resumeLibraryOwnershipAndFiles()throws Exception{
  var s=member("resume@example.test");
  var other=member("resume-other@example.test");
  String base="/api/v1/resumes";
  String body="""
   {"name":"Fictional Candidate","contact":"candidate@example.test","collection":"Backend","label":"API 1","skills":"Java, Spring Boot, C++"}
   """;
  var built=http.perform(post(base+"/build").session(s).with(csrf()).contentType("application/json").content(body))
   .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(1)).andReturn();
  String path=base+"/"+json.readTree(built.getResponse().getContentAsString()).get("id").asText();
  var raw=http.perform(get(path+"/file").session(s)).andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
   .andExpect(header().string("Cache-Control",org.hamcrest.Matchers.containsString("no-store"))).andReturn().getResponse().getContentAsByteArray();
  http.perform(get(path+"/pages/1").session(s)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
  http.perform(get(path+"/pages/2").session(s)).andExpect(status().isNotFound());
  http.perform(get(path+"/file").session(other)).andExpect(status().isNotFound());
  http.perform(get(path+"/pages/1").session(other)).andExpect(status().isNotFound());
  http.perform(delete(path).session(other).with(csrf())).andExpect(status().isNotFound());
  http.perform(get(base).session(other)).andExpect(jsonPath("$.items.length()").value(0));
  for(var user:java.util.List.of(s,other)){
   var match=http.perform(post(path+"/match").session(user).with(csrf()).contentType("application/json")
    .content("{\"keywords\":\"Java, C++, JavaScript, SQL, java\"}"));
   if(user==s)match.andExpect(status().isOk()).andExpect(jsonPath("$.score").value(50.0)).andExpect(jsonPath("$.missing[0]").value("JavaScript"));
   else match.andExpect(status().isNotFound());
  }
  pdf(s,"API 1",raw).andExpect(status().isConflict());
  pdf(s,"API 2",raw).andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(2));
  application(s,"{\"companyName\":\"Mock Co\",\"jobTitle\":\"Dev\",\"status\":\"Applied\",\"resumeVersion\":\"API 1\"}");
  http.perform(delete(path).session(s).with(csrf())).andExpect(status().isConflict());
  var uploaded=pdf(other,"API 1",raw).andExpect(status().isCreated()).andReturn();
  String foreign=base+"/"+json.readTree(uploaded.getResponse().getContentAsString()).get("id").asText();
  http.perform(delete(foreign).session(other).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(foreign+"/file").session(other)).andExpect(status().isNotFound());
 }
 @Test void invalidDocumentsAndQuota()throws Exception{
  var s=member("quota@example.test");
  pdf(s,"Invalid","%PDF-broken content%%EOF".getBytes()).andExpect(status().is(422));
  pdf(s,"Big",new byte[ResumePdf.MAX_BYTES+1]).andExpect(status().is(413));
  var raw=ResumeBuilder.build(new ResumeBuilder.Draft("Dev","a","Test","test@example.test",null,"SQL",null,null,null));
  try(var doc=org.apache.pdfbox.Loader.loadPDF(raw)){
   doc.getDocumentCatalog().setOpenAction(new org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript("void 0"));
   var output=new java.io.ByteArrayOutputStream();
   doc.save(output);
   pdf(s,"Active",output.toByteArray()).andExpect(status().is(422));
  }
  for(int i=0;i<20;i++)pdf(s,"v"+i,raw).andExpect(status().isCreated());
  pdf(s,"v21",raw).andExpect(status().is(507));
  org.junit.jupiter.api.Assertions.assertNull(Resumes.compare("","Java").score());
  org.junit.jupiter.api.Assertions.assertNull(Resumes.compare("Java","").score());
  org.junit.jupiter.api.Assertions.assertEquals(0.0,Resumes.compare("JavaScript C++","Java,C").score());
 }
 @Autowired JobFeed jobFeed;
 @Test void jobFeedScoringAndIsolation()throws Exception{
  var s=member("jobfinder@example.test");var other=member("otherfinder@example.test");
  String listing="""
   {"id":101,"companyName":"Test Studio","jobTitle":"Backend Developer","jobGeo":"India","jobLevel":"Junior",
    "jobDescription":"<p>Java and SQL</p><script>hidden</script>","jobType":["Full-Time"],
    "salaryPeriod":"yearly","salaryMin":500000,"salaryMax":700000,"salaryCurrency":"INR",
    "url":"https://jobicy.com/jobs/101-test","pubDate":"2026-12-10T00:00:00+00:00"}
   """;
  var roles=json.createArrayNode().add(json.readTree(listing)).add(json.readTree(listing.replace("101","102")))
   .add(json.readTree(listing.replace("101","103").replace("jobicy.com","example.test")));
  var root=json.createObjectNode().put("jobCount",3);root.set("jobs",roles);
  jobFeed.ingest(root);
  org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->jobFeed.ingest(json.createObjectNode()));
  db.update("update profiles set skills='Java, SQL',preferred_role='Backend Developer',preferred_locations='India',expected_salary=600000 where user_id=(select id from users where email=?)","jobfinder@example.test");
  var base="/api/v1/jobs";
  var path=base+"/jobicy-101";
  http.perform(put(base+"/preferences").session(s).with(csrf()).contentType("application/json")
    .content("{\"level\":\"Junior\",\"threshold\":90,\"alerts\":true}")).andExpect(status().isNoContent());
  http.perform(get(base).session(s).param("q","java").param("minSalary","600000").param("location","India").param("type","full-time").param("level","junior"))
   .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].match.score").value(100));
  http.perform(get(base+"/daily").session(s)).andExpect(jsonPath("$.count").value(1));
  http.perform(post(base+"/daily/read").session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(base+"/daily").session(s)).andExpect(jsonPath("$.count").value(0));
  http.perform(get(path).session(s)).andExpect(jsonPath("$.description").value("Java and SQL"));
  http.perform(put(path+"/saved").session(s)).andExpect(status().isForbidden());
  for(int n=0;n<2;n++){
   http.perform(put(path+"/saved").session(s).with(csrf())).andExpect(status().isNoContent());
   http.perform(post(path+"/report").session(s).with(csrf()).contentType("application/json")
    .content("{\"category\":\"Suspicious link\"}")).andExpect(status().isNoContent());
  }
  http.perform(get(path).session(other)).andExpect(jsonPath("$.reported").value(false)).andExpect(jsonPath("$.saved").value(false));
  http.perform(get(base).session(s).param("view","recommended")).andExpect(jsonPath("$.total").value(0));
  db.update("update job_listings set expires_at=current_timestamp where id='jobicy-101'");
  http.perform(get(base).session(s)).andExpect(jsonPath("$.total").value(0));
  http.perform(get(base).session(s).param("view","saved")).andExpect(jsonPath("$.total").value(1))
   .andExpect(jsonPath("$.items[0].available").value(false)).andExpect(jsonPath("$.items[0].url").doesNotExist());
  http.perform(put(path+"/saved").session(other).with(csrf())).andExpect(status().isNotFound());
  http.perform(delete(path+"/saved").session(s).with(csrf())).andExpect(status().isNoContent());
 }
 @Test void partialPreferencesAndSavedJobCap()throws Exception{
  var profile=new JobMatch.Profile("Java","Junior","Developer","India",new java.math.BigDecimal("300000"),"INR");
  var match=JobMatch.score(profile,"Java, Python","Any","Java Developer","Anywhere",new java.math.BigDecimal("10000"),"USD");
  org.junit.jupiter.api.Assertions.assertEquals(48,match.score());
  org.junit.jupiter.api.Assertions.assertEquals(70,match.coverage());
  var session=member("jobcap@example.test");
  var now=java.time.OffsetDateTime.now();
  var listing=new JobFeed.Listing("jobicy-500",JobFeed.LIVE,"Example","Developer","India","","","Test","Java",
    "https://jobicy.com/jobs/500-test",null,null,null,now,null);
  jobFeed.replace(JobFeed.LIVE,java.util.List.of(listing));
  var id=db.queryForObject("select id from users where email='jobcap@example.test'",java.util.UUID.class);
  for(int i=0;i<500;i++){
   db.update("insert into job_listings(id,source,company,title,location,employment_type,experience_level,description,skills,published_at,refreshed_at,valid_until) values(?,'Jobicy','Test','Test','','','','','',?,?,?)","fixture-"+i,now,now,now);
   db.update("insert into saved_jobs(user_id,job_id) values(?,?)",id,"fixture-"+i);
  }
  http.perform(put("/api/v1/jobs/jobicy-500/saved").session(session).with(csrf())).andExpect(status().is(507));
 }
 @Test void privatePracticeAndRoleTracks()throws Exception{
  var s=member("study@example.test");var other=member("study-other@example.test");
  String q="/api/v1/prep/questions";
  http.perform(get(q)).andExpect(status().isUnauthorized());
  http.perform(get(q).session(s).param("role","Frontend Developer").param("category","Technical").param("limit","2"))
   .andExpect(jsonPath("$.total").value(6)).andExpect(jsonPath("$.items.length()").value(2));
  http.perform(get(q).session(s).param("topic","Java").param("q","HashMap")).andExpect(jsonPath("$.total").value(1));
  http.perform(get(q).session(s).param("category","HR")).andExpect(jsonPath("$.total").value(8));
  String path=q+"/1";
  http.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"answer\":\"   \",\"state\":\"Ready\"}")).andExpect(status().isBadRequest());
  for(String state:java.util.List.of("Review","Ready")){
   http.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"answer\":\"my example\",\"state\":\""+state+"\"}"))
    .andExpect(status().isNoContent());
  }
  http.perform(get(path).session(other)).andExpect(jsonPath("$.state").value("New")).andExpect(jsonPath("$.answer").doesNotExist());
  http.perform(delete(path).session(other).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(path).session(s)).andExpect(jsonPath("$.answer").value("my example"));
  http.perform(get(q).session(s).param("state","Practiced")).andExpect(jsonPath("$.total").value(1));
  http.perform(get("/api/v1/prep/summary").session(s)).andExpect(jsonPath("$.practiced").value(1)).andExpect(jsonPath("$.ready").value(1))
   .andExpect(jsonPath("$.score").value(0)).andExpect(jsonPath("$.total").value(38));
  http.perform(delete(path).session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(q).session(s).param("state","Review")).andExpect(jsonPath("$.total").value(0));
  http.perform(get(path).session(s)).andExpect(jsonPath("$.state").value("New"));
 }
 private org.springframework.test.web.servlet.ResultActions grade(MockHttpSession session,String key,String answers)throws Exception{
  return http.perform(post("/api/v1/prep/tests/numbers/submit").session(session).with(csrf()).header("Idempotency-Key",key)
   .contentType("application/json").content("{\"answers\":"+answers+"}"));
 }
 @Test void aptitudeResultsAndReplay()throws Exception{
  var s=member("quiz@example.test");var other=member("other-quiz@example.test");
  String base="/api/v1/prep/";
  http.perform(get(base+"tests/numbers").session(s)).andExpect(jsonPath("$.length()").value(6))
   .andExpect(jsonPath("$[0].solution").doesNotExist()).andExpect(jsonPath("$[0].explanation").doesNotExist());
  String key=java.util.UUID.randomUUID().toString();
  String answers="{\"1\":2,\"2\":0,\"3\":3,\"4\":1,\"5\":2,\"6\":1}";
  String wrong=answers.replace("\"1\":2","\"1\":0");
  grade(s,key,"{\"1\":2}").andExpect(status().isBadRequest());
  grade(s,key,answers.replace(":3",":8")).andExpect(status().isBadRequest());
  var response=grade(s,key,answers).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(100.0))
   .andExpect(jsonPath("$.items[0].solution").value(2)).andReturn();
  String id=json.readTree(response.getResponse().getContentAsString()).get("id").asText();
  grade(s,key,answers).andExpect(jsonPath("$.id").value(id));
  grade(s,key,wrong).andExpect(status().isConflict());
  grade(s,java.util.UUID.randomUUID().toString(),wrong).andExpect(jsonPath("$.earned").value(5));
  http.perform(get(base+"results/"+id).session(other)).andExpect(status().isNotFound());
  http.perform(get(base+"results").session(other)).andExpect(jsonPath("$.total").value(0));
  http.perform(get(base+"results").session(s)).andExpect(jsonPath("$.total").value(2));
  http.perform(get(base+"summary").session(s)).andExpect(jsonPath("$.earned").value(6))
   .andExpect(jsonPath("$.possible").value(18)).andExpect(jsonPath("$.score").value(33.3));
  org.junit.jupiter.api.Assertions.assertNull(Preparation.percentage(0,0));
 }
 private String offer(MockHttpSession s,String body)throws Exception{
  var res=http.perform(post("/api/v1/offers").session(s).with(csrf()).contentType("application/json").content(body))
   .andExpect(status().isCreated()).andReturn();
  return json.readTree(res.getResponse().getContentAsString()).get("id").asText();
 }
 @Test void privateOfferComparisonAndEstimates()throws Exception{
  var s=member("offer@example.test");var other=member("offer-other@example.test");
  String base="/api/v1/offers";
  String body="""
   {"company":"Test Birch","title":"Analyst","base":600000,"ctc":800000,"deductions":60000,
   "currency":"INR","workMode":"Hybrid","ratings":{"pay":5,"growth":3}}
   """;
  String first=offer(s,body);
  String second=offer(s,body.replace("Birch","Beech").replace("INR","USD").replace("60000,","null,"));
  String foreign=offer(other,body);
  String path=base+"/"+first;
  http.perform(get(path).session(other)).andExpect(status().isNotFound());
  http.perform(delete(path).session(other).with(csrf()).header("If-Match",1)).andExpect(status().isNotFound());
  http.perform(get(path).session(s)).andExpect(jsonPath("$.estimate.monthly").value(45000))
   .andExpect(jsonPath("$.score").value(org.hamcrest.Matchers.nullValue()));
  String weights="""
   {"weights":{"pay":3,"growth":1,"balance":0,"location":0,"reputation":0,"benefits":0,"security":0,"role":0}}
   """;
  http.perform(put(base+"/weights").session(s).with(csrf()).contentType("application/json").content(weights.replace(":3",":0").replace(":1",":0")))
   .andExpect(status().isBadRequest());
  http.perform(put(base+"/weights").session(s).with(csrf()).contentType("application/json").content(weights)).andExpect(status().isNoContent());
  String ids=json.writeValueAsString(java.util.Map.of("ids",java.util.List.of(first,second)));
  http.perform(post(base+"/compare").session(s).with(csrf()).contentType("application/json").content(ids))
   .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].score").value(90.0))
   .andExpect(jsonPath("$.items[1].estimate").value(org.hamcrest.Matchers.nullValue()));
  http.perform(post(base+"/compare").session(s).with(csrf()).contentType("application/json").content(ids.replace(second,foreign)))
   .andExpect(status().isNotFound());
  http.perform(get(base).session(other)).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.weights.pay").value(25));
  http.perform(put(path).session(s).with(csrf()).header("If-Match",1).contentType("application/json").content(body.replace("Analyst","Engineer")))
   .andExpect(jsonPath("$.revision").value(2)).andExpect(jsonPath("$.title").value("Engineer"));
  http.perform(delete(path).session(s).with(csrf()).header("If-Match",1)).andExpect(status().isPreconditionFailed());
  http.perform(delete(path).session(s).with(csrf()).header("If-Match",2)).andExpect(status().isNoContent());
  http.perform(post("/api/v1/salary").session(s).with(csrf()).contentType("application/json")
    .content("{\"currency\":\"GBP\",\"base\":1000,\"deductions\":1}")).andExpect(jsonPath("$.monthly").value(83.25));
  http.perform(post("/api/v1/salary").session(s).with(csrf()).contentType("application/json")
    .content("{\"currency\":\"EUR\",\"base\":1,\"deductions\":2}")).andExpect(status().isBadRequest());
 }
 @Test void analyticsDeduplicatesOffersAndMeasuresExplicitResponses()throws Exception{
  var s=member("metrics@example.test");var other=member("metrics-other@example.test");
  String role="""
   {"companyName":"Test Birch","jobTitle":"Dev","status":"Interview","submittedOn":"2025-01-01",
   "firstResponseOn":"2025-01-04","source":"Referral","resumeVersion":"Backend v1","requiredSkills":"Java, SQL, java"}
   """;
  String app=application(s,role);
  application(s,role.replace("Dev","Cloud").replace("Interview","Rejected").replace("2025-01-04","2025-01-06"));
  application(s,"{\"companyName\":\"Sample\",\"jobTitle\":\"Draft\",\"status\":\"Saved\"}");
  String body="""
   {"company":"Test Birch","title":"Dev","base":500000,"ctc":600000,"currency":"INR","workMode":"Remote","ratings":{},"applicationId":"%s"}
   """.formatted(app);
  offer(s,body);offer(s,body.replace("600000","900000"));
  http.perform(post("/api/v1/offers").session(other).with(csrf()).contentType("application/json").content(body)).andExpect(status().isNotFound());
  http.perform(get("/api/v1/analytics").session(s).param("from","2025-01-01").param("to","2025-01-01"))
   .andExpect(jsonPath("$.total.submitted").value(2)).andExpect(jsonPath("$.total.offers").value(1))
   .andExpect(jsonPath("$.total.responseDays").value(4.0)).andExpect(jsonPath("$.total.success").value(50.0))
   .andExpect(jsonPath("$.companies[0].rejected").value(1)).andExpect(jsonPath("$.resumes[0].label").value("Backend v1"))
   .andExpect(jsonPath("$.sources[0].interviewRate").value(50.0)).andExpect(jsonPath("$.weeks[0].label").value("2024-12-30"))
   .andExpect(jsonPath("$.skills[0].count").value(2));
  http.perform(get("/api/v1/dashboard").session(s)).andExpect(jsonPath("$.offers").value(1));
  http.perform(get("/api/v1/analytics").session(other)).andExpect(jsonPath("$.total.submitted").value(0))
   .andExpect(jsonPath("$.total.responseDays").value(org.hamcrest.Matchers.nullValue()));
  http.perform(post("/api/v1/applications").session(s).with(csrf()).contentType("application/json").content(role.replace("2025-01-04","2024-12-31")))
   .andExpect(status().isBadRequest());
  http.perform(delete("/api/v1/applications/"+app).session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get("/api/v1/analytics").session(s)).andExpect(jsonPath("$.total.offers").value(0));
 }
 @Autowired Assistant assistant;
 private static final String GUIDE="/api/v1/assistant";
 private String key(){return java.util.UUID.randomUUID().toString();}
 private org.springframework.test.web.servlet.ResultActions coach(MockHttpSession s,String id,String body)throws Exception{
  return http.perform(post(GUIDE).session(s).with(csrf()).header("Idempotency-Key",id).contentType("application/json").content(body));
 }
 @Test void assistantConsentScopeAndReplay()throws Exception{
  var s=member("guide@example.test");var other=member("secondguide@example.test");
  var app=application(s,"{\"companyName\":\"Cedar\",\"jobTitle\":\"Dev\",\"status\":\"Applied\",\"requiredSkills\":\"Java, SQL\"}");
  var id=key();
  String request="{\"task\":\"cover\",\"prompt\":\"\",\"applicationId\":\""+app+"\",\"useProfile\":true,\"useMetrics\":true,\"consent\":true}";
  coach(s,id,request.replace("true}","false}")).andExpect(status().isForbidden());
  coach(other,id,request).andExpect(status().isNotFound());
  http.perform(post(GUIDE).session(s).contentType("application/json").content(request)).andExpect(status().isForbidden());
  for(int i=0;i<2;i++)coach(s,id,request).andExpect(status().isOk()).andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("Dev position at Cedar")));
  coach(s,id,request.replace("cover","gap")).andExpect(status().isConflict());
  http.perform(get(GUIDE+"/"+id).session(other)).andExpect(status().isNotFound());
  http.perform(delete(GUIDE).session(s).with(csrf())).andExpect(status().isNoContent());
  coach(s,id,request).andExpect(status().isConflict());
  http.perform(get(GUIDE).session(s)).andExpect(jsonPath("$.textLeft").value(19)).andExpect(jsonPath("$.items").isEmpty());
 }
 @Test void assistantLimitsAndRetention()throws Exception{
  var s=member("guidepractice@example.test");
  String id=key(),voice="{\"task\":\"voice\",\"prompt\":\"Java\"}";
  coach(s,id,voice).andExpect(status().isOk());
  String response="{\"task\":\"answer\",\"prompt\":\"During a project my goal was clear. I tested the result.\",\"position\":1,\"parentId\":\""+id+"\"}";
  coach(s,key(),response).andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("4/4")));
  coach(s,key(),response).andExpect(status().isConflict());
  for(int i=1;i<3;i++)coach(s,key(),voice).andExpect(status().isOk());
  coach(s,key(),voice).andExpect(status().isTooManyRequests());
  for(int i=1;i<20;i++)coach(s,key(),voice.replace("voice","roadmap")).andExpect(status().isOk());
  coach(s,key(),voice.replace("voice","roadmap")).andExpect(status().isTooManyRequests());
  db.update("update assistant_turns set expires_at=? where request_key=? or parent_id=?",java.time.OffsetDateTime.now().minusDays(1),java.util.UUID.fromString(id),java.util.UUID.fromString(id));
  http.perform(get(GUIDE+"/"+id).session(s)).andExpect(status().isNotFound());
  assistant.expire();
  org.junit.jupiter.api.Assertions.assertEquals(0,db.queryForObject("select count(*) from assistant_turns where request_key=? or parent_id=?",Integer.class,java.util.UUID.fromString(id),java.util.UUID.fromString(id)));
 }
 private static final String ADMIN="/api/v1/admin/",INBOX="/api/v1/notifications";
 @Autowired Notifications notifications;
 @Test void operationsRequireGrantAndCompletedChallenge()throws Exception{
  String email="manager@example.test";
  var s=member(email);var other=member("pilot-member@example.test");
  http.perform(get(ADMIN+"users").session(other)).andExpect(status().isForbidden());
  db.update("insert into administrators select id from users where email=?",email);
  http.perform(get(ADMIN+"overview").session(s)).andExpect(status().isForbidden());
  var enroll=securePost(s,"security/enroll","password",EXAMPLE_PASSWORD,200);
  byte[] secret=new org.apache.commons.codec.binary.Base32().decode(json.readTree(enroll.getResponse().getContentAsString()).get("key").asText());
  var confirmation=securePost(s,"security/confirm","code",FactorService.totp(secret,java.time.Instant.now().getEpochSecond()/30),200);
  var admin=login(email,EXAMPLE_PASSWORD,202);
  securePost(admin,"sessions/challenge","code",json.readTree(confirmation.getResponse().getContentAsString()).get(0).asText(),204);
  for(String tab:java.util.List.of("overview","users","jobs","reports","questions","aptitude","announcements","logs"))
   http.perform(get(ADMIN+tab).session(admin)).andExpect(status().isOk());
  http.perform(get(ADMIN+"applications").session(admin)).andExpect(status().isNotFound());
  var target=db.queryForObject("select id from users where email='pilot-member@example.test'",java.util.UUID.class).toString();
  securePost(other,"admin/suspend","id",target,403);
  securePost(admin,"admin/suspend","id",target,204);
  http.perform(get("/api/v1/me").session(other)).andExpect(status().isUnauthorized());
  securePost(admin,"admin/activate","id",target,204);
  var reactivated=login("pilot-member@example.test",EXAMPLE_PASSWORD,204);
  http.perform(post(ADMIN+"question").session(admin).with(csrf()).contentType("application/json").content("""
   {"category":"HR","topic":"Practice","difficulty":"Easy","prompt":"Fixture question","guidance":"Use an example"}
   """)).andExpect(status().isNoContent());
  int qid=db.queryForObject("select id from practice_questions where prompt='Fixture question'",Integer.class);
  securePost(admin,"admin/archiveQuestion","id",String.valueOf(qid),204);
  http.perform(get("/api/v1/prep/questions/"+qid).session(reactivated)).andExpect(status().isNotFound());
  http.perform(post(ADMIN+"test").session(admin).with(csrf()).contentType("application/json").content("""
   {"title":"Fixture quiz","prompt":"2+3","choices":["5","6","7","8"],"solution":0,"explanation":"Addition"}
   """)).andExpect(status().isNoContent());
  String quiz=db.queryForObject("select id from aptitude_tests where title='Fixture quiz'",String.class);
  http.perform(get("/api/v1/prep/tests/"+quiz).session(reactivated)).andExpect(jsonPath("$[0].solution").doesNotExist());
  securePost(admin,"admin/archiveTest","id",quiz,204);
  http.perform(get("/api/v1/prep/tests/"+quiz).session(reactivated)).andExpect(status().isNotFound());
  securePost(admin,"admin/announce","body","Test announcement",204);
  db.update("delete from announcements where body='Test announcement'");
  try{
   http.perform(post(ADMIN+"limits").session(admin).with(csrf()).contentType("application/json").content("""
    {"texts":0,"voices":3,"emails":10,"resumes":20,"bookmarks":500}
    """)).andExpect(status().isNoContent());
   coach(reactivated,key(),"{\"task\":\"ask\",\"prompt\":\"Java\"}").andExpect(status().isTooManyRequests());
  }finally{db.update("update operational_limits set texts=20");}
 }
 @Test void notificationSchedulesIsolationAndPreview()throws Exception{
  var s=member("alerts9@example.test");var other=member("noalerts9@example.test");
  var u=db.queryForObject("select id from users where email='alerts9@example.test'",java.util.UUID.class);
  var sunday=java.time.Instant.parse("2030-01-06T03:30:00Z");
  application(s,"{\"companyName\":\"North\",\"jobTitle\":\"Intern\",\"status\":\"Saved\",\"deadline\":\"2030-01-09\"}");
  String settings="""
   {"enabled":true,"daily":true,"weekly":true,"email":true,"hour":9,"early":3,"late":1,"follow":7}
   """;
  http.perform(put(INBOX+"/preferences").session(s).with(csrf()).contentType("application/json").content(settings)).andExpect(status().isNoContent());
  notifications.generate(u,sunday.minusSeconds(1));
  http.perform(get(INBOX).session(s)).andExpect(jsonPath("$.unread").value(0));
  notifications.generate(u,sunday);notifications.generate(u,sunday);
  var result=http.perform(get(INBOX).session(s)).andExpect(jsonPath("$.unread").value(3)).andReturn();
  var id=java.util.UUID.fromString(json.readTree(result.getResponse().getContentAsString()).at("/items/0/id").asText());
  notifications.deliver(u,id);notifications.deliver(u,id);
  org.mockito.Mockito.verify(mail).preview(org.mockito.ArgumentMatchers.eq(id),org.mockito.ArgumentMatchers.anyString());
  var second=db.queryForList("select id from notices where user_id=? and mail_state='queued'",java.util.UUID.class,u).getFirst();
  try{
   db.update("update operational_limits set emails=1");
   notifications.deliver(u,second);
   org.junit.jupiter.api.Assertions.assertEquals("limited",db.queryForObject("select mail_state from notices where id=?",String.class,second));
  }finally{db.update("update operational_limits set emails=10");}
  http.perform(post(INBOX+"/"+id+"/read").session(other).with(csrf())).andExpect(status().isNotFound());
  http.perform(post(INBOX+"/"+id+"/read").session(s).with(csrf())).andExpect(status().isNoContent());
  http.perform(get(INBOX).session(s)).andExpect(jsonPath("$.unread").value(2));
 }
}
