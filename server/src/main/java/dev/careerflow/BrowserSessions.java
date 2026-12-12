package dev.careerflow;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import static dev.careerflow.AccountAccess.digest;

@Component
class BrowserSessions {
 private final JdbcTemplate db;
 private final boolean secure;
 BrowserSessions(JdbcTemplate db,@Value("${server.servlet.session.cookie.secure:true}") boolean secure){
  this.db=db;this.secure=secure;
 }
 private void set(HttpServletResponse response,String name,String value,int days){
  var cookie=ResponseCookie.from(name,value).path("/").secure(secure).httpOnly(true)
      .sameSite("Lax").maxAge(Duration.ofDays(days)).build();
  response.addHeader("Set-Cookie",cookie.toString());
 }
 void complete(HttpServletRequest req,HttpServletResponse res,UUID user,boolean remember){
  if(remember)set(res,"JSESSIONID",req.getSession().getId(),7);
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  var cookies=req.getCookies();
  String token=cookies==null?null:Arrays.stream(cookies)
     .filter(c->"CF_DEVICE".equals(c.getName())&&c.getValue().matches("[a-f0-9]{64}"))
     .map(Cookie::getValue).findFirst().orElse(null);
  if(token!=null && db.update("update login_devices set last_seen=? where user_id=? and fingerprint=? and last_seen>?",
      now,user,digest(user+token),now.minusDays(30))==1){
   set(res,"CF_DEVICE",token,30);
   return;
  }
  if(db.queryForObject("select count(*) from login_devices where user_id=?",Integer.class,user)>0)
   db.update("insert into login_alerts(id,user_id) values(?,?)",UUID.randomUUID(),user);
  db.update("delete from login_devices where user_id=? and last_seen<=?",user,now.minusDays(30));
  token=HexFormat.of().formatHex(FactorService.random(32));
  db.update("insert into login_devices(user_id,fingerprint,last_seen) values(?,?,?)",user,digest(user+token),now);
  set(res,"CF_DEVICE",token,30);
 }
 void expire(HttpServletResponse response){set(response,"JSESSIONID","",0);}
}
