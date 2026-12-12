package dev.careerflow;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static dev.careerflow.AccountAccess.digest;

@RestController
@RequestMapping("/api/v1/sessions")
class LoginSessions {
 private final JdbcTemplate db;
 LoginSessions(JdbcTemplate db){this.db=db;}

 void login(HttpServletRequest req,HttpServletResponse res,Authentication auth){
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  String hash=digest(req.getSession().getId());
  db.update("insert into sessions(id,user_id,digest,started_at,expires_at) select ?,id,?,?,? from users where email=? and account_state='ACTIVE'",
     UUID.randomUUID(),hash,now,now.plusDays(7),auth.getName());
  res.setStatus(204);
 }

 void logout(HttpServletRequest req,HttpServletResponse res,Authentication auth){
  var session=req.getSession(false);
  if(session!=null)db.update("delete from sessions where digest=?",digest(session.getId()));
 }

 Filter guard(){
  return (request,response,chain)->{
   var req=(HttpServletRequest)request;
   var auth=SecurityContextHolder.getContext().getAuthentication();
   if(auth!=null && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_USER"))){
    var session=req.getSession(false);
    if(session==null || db.queryForObject("""
     select count(*) from sessions s join users u on s.user_id=u.id
     where s.digest=? and u.email=? and s.expires_at>current_timestamp and u.account_state='ACTIVE'
     """,Integer.class,digest(session.getId()),auth.getName())!=1){
     SecurityContextHolder.clearContext();
     if(session!=null)session.invalidate();
     ((HttpServletResponse)response).setStatus(401);
     return;
    }
   }
   chain.doFilter(request,response);
  };
 }

 @GetMapping
 List<Map<String,Object>> list(Authentication auth,HttpSession session){
  return db.queryForList("""
   select id,started_at as "startedAt",expires_at as "expiresAt",digest=? as "currentSession"
   from sessions where user_id=(select id from users where email=?) and expires_at>current_timestamp
   order by started_at desc
   """,digest(session.getId()),auth.getName());
 }

 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 void revoke(Authentication auth,@PathVariable UUID id){
  if(db.update("delete from sessions where id=? and user_id=(select id from users where email=?)",id,auth.getName())!=1)
   throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 }
}
