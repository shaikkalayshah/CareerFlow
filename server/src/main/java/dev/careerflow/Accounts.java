package dev.careerflow;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class Accounts {
 private final JdbcTemplate db;
 private final BCryptPasswordEncoder encoder;
 private final AccountAccess access;
 Accounts(JdbcTemplate db, BCryptPasswordEncoder encoder, AccountAccess access){this.access=access;this.db=db;this.encoder=encoder;}
 record Signup(@NotBlank @Email @Size(max=254) String email,
   @NotBlank @Size(min=12,max=72) String password,@NotBlank @Size(max=80) String name){}
 record Profile(@NotBlank @Size(max=80) String name,@NotNull @Size(max=800) String skills,
   @NotBlank @Size(max=120) String preferredRole,@Min(1) int weeklyGoal,
   @NotBlank String timezone,@NotNull @Pattern(regexp="INR|USD|GBP|EUR") String currency){}
 @GetMapping("/health/live") Map<String,String> live(){return Map.of("status","UP");}
 @GetMapping("/api/v1/csrf") Map<String,String> csrf(CsrfToken token){
  return Map.of("headerName",token.getHeaderName(),"token",token.getToken());
 }
 @PostMapping("/api/v1/auth/register") @ResponseStatus(HttpStatus.CREATED) @Transactional
 void register(@RequestBody @Valid Signup s){
  access.requireConfigured();
  if(s.password.getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID id=UUID.randomUUID();
  try{
   db.update("insert into users(id,email,password_hash,account_state) values(?,?,?,'PENDING')",id,s.email.trim().toLowerCase(Locale.ROOT),encoder.encode(s.password));
   db.update("insert into profiles(user_id,display_name) values(?,?)",id,s.name.trim());
   access.issue(s.email,"VERIFY");
  }catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT);}
 }
 @GetMapping("/api/v1/me") Map<String,Object> me(Principal p){
  return db.queryForMap("select email, display_name as name, skills, preferred_role as \"preferredRole\", weekly_goal as \"weeklyGoal\", timezone, currency, onboarded from profiles join users on user_id=id where email=?",p.getName());
 }
 @PutMapping("/api/v1/me") @Transactional
 Map<String,Object> onboard(Principal p,@RequestBody @Valid Profile profile){
  if(!ZoneId.getAvailableZoneIds().contains(profile.timezone))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  db.update("update profiles set display_name=?,skills=?,preferred_role=?,weekly_goal=?,timezone=?,currency=?,onboarded=true where user_id=(select id from users where email=?)",
   profile.name,profile.skills,profile.preferredRole,profile.weeklyGoal,profile.timezone,profile.currency,p.getName());
  return me(p);
 }
}
