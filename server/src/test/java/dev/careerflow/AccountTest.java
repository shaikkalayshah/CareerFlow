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

@SpringBootTest(properties={"spring.datasource.url=${TEST_JDBC:jdbc:h2:mem:account;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}","spring.datasource.username=${TEST_USER:sa}","spring.datasource.password="})
@AutoConfigureMockMvc
class AccountTest {
 @Autowired MockMvc http;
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
}
