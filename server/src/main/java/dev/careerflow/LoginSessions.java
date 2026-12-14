package dev.careerflow;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.time.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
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
 private final FactorService factors;
 private final BrowserSessions browser;
 LoginSessions(JdbcTemplate db,FactorService factors,BrowserSessions browser){this.browser=browser;this.db=db;this.factors=factors;}

 @Transactional
 public void login(HttpServletRequest req,HttpServletResponse res,Authentication auth){
  start(req,res,auth.getName());
 }

 static void clear(HttpServletRequest req){
  SecurityContextHolder.clearContext();
  if(req.getSession(false)!=null)req.getSession().invalidate();
 }

 private void establish(HttpServletRequest req,HttpServletResponse res,String email){
  var context=SecurityContextHolder.createEmptyContext();
  context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(email,null,List.of(new SimpleGrantedAuthority("ROLE_USER"))));
  SecurityContextHolder.setContext(context);
  new HttpSessionSecurityContextRepository().saveContext(context,req,res);
 }

 @Transactional
 public boolean start(HttpServletRequest req,HttpServletResponse res,String email){
  clear(req);
  UUID id=db.queryForObject("select id from users where email=? and account_state='ACTIVE' for update",UUID.class,email);
  boolean pending=factors.enabled(id);
  boolean remember="POST".equals(req.getMethod())&&"true".equals(req.getParameter("remember"));
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  db.update("insert into sessions(id,user_id,digest,started_at,expires_at,pending,remembered) values(?,?,?,?,?,?,?)",
    UUID.randomUUID(),id,digest(req.getSession().getId()),now,pending?now.plusMinutes(5):now.plusDays(7),pending,remember);
  if(!pending){establish(req,res,email);browser.complete(req,res,id,remember);}
  res.setStatus(pending?202:204);
  return pending;
 }

 record Challenge(@NotBlank @Pattern(regexp="[0-9]{6}|[a-f0-9]{24}") String code){}
 @PostMapping("/challenge") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void finish(HttpServletRequest req,HttpServletResponse res,@RequestBody @Valid Challenge input){
  var session=req.getSession(false);
  if(session==null)throw FactorService.invalid();
  String old=digest(session.getId());
  var users=db.queryForList("""
   select u.id,u.email,s.remembered from users u join sessions s on s.user_id=u.id
   where s.digest=? and s.pending=true and s.expires_at>current_timestamp and u.account_state='ACTIVE' for update
   """,old);
  if(users.isEmpty())throw FactorService.invalid();
  UUID id=(UUID)users.getFirst().get("id");
  factors.check(id,input.code);
  req.changeSessionId();
  if(db.update("update sessions set pending=false,mfa_verified=true,digest=?,expires_at=? where digest=? and pending=true",
     digest(session.getId()),OffsetDateTime.now().plusDays(7),old)!=1)throw FactorService.invalid();
  establish(req,res,users.getFirst().get("email").toString());
  browser.complete(req,res,id,Boolean.TRUE.equals(users.getFirst().get("remembered")));
 }

 void logout(HttpServletRequest req,HttpServletResponse res,Authentication auth){
  var session=req.getSession(false);
  browser.expire(res);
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
     where s.pending=false and s.digest=? and u.email=? and s.expires_at>current_timestamp and u.account_state='ACTIVE'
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
   select id,remembered,started_at as "startedAt",expires_at as "expiresAt",digest=? as "currentSession"
   from sessions where pending=false and user_id=(select id from users where email=?) and expires_at>current_timestamp
   order by started_at desc
   """,digest(session.getId()),auth.getName());
 }

 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 void revoke(Authentication auth,@PathVariable UUID id){
  if(db.update("delete from sessions where id=? and user_id=(select id from users where email=?)",id,auth.getName())!=1)
   throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 }
}
