package dev.careerflow;

import java.net.*;
import java.net.http.*;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "server.address=127.0.0.1","server.servlet.session.cookie.secure=false",
 "spring.datasource.url=${TEST_JDBC:jdbc:h2:mem:cookie;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}",
 "spring.datasource.username=${TEST_USER:sa}","spring.datasource.password="})
class SessionHttpTest {
 @LocalServerPort int port;
 @Autowired JdbcTemplate db;
 @Autowired BCryptPasswordEncoder hashes;
 @Autowired ObjectMapper json;

 private HttpRequest.Builder request(String path){
  return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path));
 }

 @Test void noPublicRegistrationWithoutMail() throws Exception {
  try(var client=HttpClient.newHttpClient()){
   var result=client.send(request("auth/register").GET().build(),HttpResponse.BodyHandlers.ofString());
   assertEquals(200,result.statusCode());
   assertEquals("{\"localMailbox\":false}",result.body());
  }
 }

 @Test void rememberAndRevokeOverHttp() throws Exception {
  UUID id=UUID.randomUUID();
  db.update("insert into users(id,email,password_hash,account_state,verified_at) values(?,?,?,'ACTIVE',current_timestamp)",
    id,"browser@example.test",hashes.encode("example-browser-test"));
  var jar=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
  try(var client=HttpClient.newBuilder().cookieHandler(jar).version(HttpClient.Version.HTTP_1_1).build()){
   var text=HttpResponse.BodyHandlers.ofString();
   var csrf=json.readTree(client.send(request("csrf").GET().build(),text).body());
   var login=client.send(request("auth/login").header(csrf.get("headerName").asText(),csrf.get("token").asText())
      .header("Content-Type","application/x-www-form-urlencoded")
      .POST(HttpRequest.BodyPublishers.ofString("email=browser%40example.test&password=example-browser-test&remember=true")).build(),text);
   assertEquals(204,login.statusCode());
   var cookie=jar.getCookieStore().getCookies().stream().filter(c->c.getName().equals("JSESSIONID")).findFirst().orElseThrow();
   assertTrue(cookie.isHttpOnly() && cookie.getMaxAge()>0 && cookie.getMaxAge()<=604800);
   var check=request("sessions").GET().build();
   assertEquals(200,client.send(check,text).statusCode());
   db.update("delete from sessions where user_id=?",id);
   assertEquals(401,client.send(check,text).statusCode());
  }finally{db.update("delete from users where id=?",id);}
 }
}
