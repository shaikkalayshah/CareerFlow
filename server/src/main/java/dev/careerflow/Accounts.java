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
 @GetMapping("/health/live") Map<String,String> live(){return Map.of("status","UP");}
 @GetMapping("/health/ready") Map<String,String> ready(){
  db.queryForObject("select count(*) from operational_limits where id=1",Integer.class);
  return Map.of("status","UP");
 }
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
}
