package dev.careerflow;

import java.util.*;
import java.security.Principal;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static dev.careerflow.AccountAccess.digest;

@RestController
@RequestMapping("/api/v1/security")
class SecuritySettings {
 private final JdbcTemplate db;
 private final FactorService factors;
 private final BCryptPasswordEncoder hashes;

 SecuritySettings(JdbcTemplate db,FactorService factors,BCryptPasswordEncoder hashes){
  this.db=db;this.factors=factors;this.hashes=hashes;
 }
 record Password(@NotBlank @Size(max=72) String password){}
 record Confirmation(@NotBlank @Size(max=72) String password,@NotBlank @Size(max=24) String code){}
 private UUID verify(Principal principal,String password){
  var account=db.queryForMap("select id,password_hash from users where email=? and account_state='ACTIVE' for update",principal.getName());
  if(!hashes.matches(password,account.get("password_hash").toString()))throw FactorService.invalid();
  return (UUID)account.get("id");
 }

 @GetMapping
 Map<String,Object> status(Principal principal){
  UUID id=db.queryForObject("select id from users where email=?",UUID.class,principal.getName());
  return Map.of("available",factors.configured(),"enabled",factors.enabled(id),
    "linked",db.queryForList("select provider from oauth_accounts where user_id=?",String.class,id));
 }

 @PostMapping("/enroll") @Transactional
 Map<String,String> enroll(Principal principal,HttpSession session,@Valid @RequestBody Password input){
  var result=factors.begin(verify(principal,input.password));
  session.setAttribute("setup",result.setup());
  return Map.of("key",result.manualKey());
 }

 @PostMapping("/confirm") @Transactional
 List<String> confirm(Principal principal,HttpSession session,@Valid @RequestBody LoginSessions.Challenge input){
  UUID id=db.queryForObject("select id from users where email=? for update",UUID.class,principal.getName());
  var codes=factors.activate(id,(FactorService.Setup)session.getAttribute("setup"),input.code());
  session.removeAttribute("setup");
  db.update("delete from sessions where user_id=? and digest<>?",id,digest(session.getId()));
  return codes;
 }

 @PostMapping("/disable") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void disable(Principal principal,HttpSession session,@Valid @RequestBody Confirmation input){
  UUID id=verify(principal,input.password);
  factors.check(id,input.code);
  db.update("delete from factors where user_id=?",id);
  db.update("delete from sessions where user_id=? and digest<>?",id,digest(session.getId()));
 }

 @PostMapping("/unlink/{provider}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void unlink(Principal principal,@PathVariable String provider,@Valid @RequestBody Password input){
  UUID id=verify(principal,input.password);
  db.update("delete from oauth_accounts where user_id=? and provider=?",id,provider);
 }

 @PostMapping("/link/{provider}") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void link(Principal principal,HttpSession session,@PathVariable String provider,@Valid @RequestBody Password input){
  UUID id=verify(principal,input.password);
  session.setAttribute("link",new SocialLogin.Intent(provider,id,digest(session.getId()),System.currentTimeMillis()+300000));
 }
}
