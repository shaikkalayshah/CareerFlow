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
 @Autowired com.fasterxml.jackson.databind.ObjectMapper json;
 @Test void anonymous() throws Exception {http.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());}
 @Test void forbidMissingCsrf() throws Exception {http.perform(post("/api/v1/auth/register")).andExpect(status().isForbidden());}
 @Test void invalidSignup() throws Exception {http.perform(post("/api/v1/auth/register").with(csrf()).contentType("application/json").content("{}")).andExpect(status().isBadRequest());}
 @Test void twoAccounts() throws Exception {
  String path="";
  for(String name:new String[]{"Mira","Dev"}){
   String email=name.toLowerCase()+"@example.test";
   String body="{\"email\":\""+email+"\",\"name\":\""+name+"\",\"password\":\"fictional-pass-998\"}";
   for(int expected:new int[]{201,409})http.perform(post("/api/v1/auth/register").with(csrf()).contentType("application/json").content(body)).andExpect(status().is(expected));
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
