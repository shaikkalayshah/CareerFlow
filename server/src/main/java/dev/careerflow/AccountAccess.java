package dev.careerflow;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
class AccountAccess {
 private static final SecureRandom RANDOM=new SecureRandom();
 private final JdbcTemplate db;
 private final BCryptPasswordEncoder encoder;
 private final AccountMail mail;
 AccountAccess(JdbcTemplate db,BCryptPasswordEncoder encoder,AccountMail mail){
  this.db=db;this.encoder=encoder;this.mail=mail;
 }
 record Address(@NotBlank @Email @Size(max=254) String email){}
 record Code(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token){}
 record Reset(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token,
              @NotBlank @Size(min=12,max=72) String password){}

 static String digest(String value){
  try{
   return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
  }catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }

 @GetMapping("/register")
 Map<String,Boolean> registrationOptions(){return mail.external()?Map.of("localMailbox",false,"email",true,"gmail",mail.gmail()):Map.of("localMailbox",mail.configured());}

 @PostMapping("/resend") @Transactional @ResponseStatus(HttpStatus.ACCEPTED)
 void resend(@RequestBody @Valid Address address){issue(address.email(),"VERIFY");}

 @PostMapping("/forgot") @Transactional @ResponseStatus(HttpStatus.ACCEPTED)
 void forgot(@RequestBody @Valid Address address){issue(address.email(),"RESET");}

 void requireConfigured(){mail.requireDelivery();}
 void issue(String input,String purpose){
  mail.requireDelivery();
  String email=input.trim().toLowerCase(Locale.ROOT);
  var users=db.queryForList("select id from users where email=? and account_state=? for update",
       UUID.class,email,purpose.equals("RESET")?"ACTIVE":"PENDING");
  if(users.isEmpty())return;
  var id=users.getFirst();
  var now=OffsetDateTime.now(ZoneOffset.UTC);
  if(db.queryForObject("select count(*) from verification_tokens where user_id=? and purpose=? and issued_at>?",
       Integer.class,id,purpose,now.minusMinutes(1))>0)return;
  byte[] secret=new byte[32];RANDOM.nextBytes(secret);
  String token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
  db.update("delete from verification_tokens where user_id=? and purpose=?",id,purpose);
  db.update("insert into verification_tokens(user_id,purpose,digest,issued_at,expires_at) values(?,?,?,?,?)",
    id,purpose,digest(token),now,purpose.equals("RESET")?now.plusMinutes(15):now.plusHours(24));
  mail.deliver(email,purpose,token);
 }

 private UUID consume(String raw,String purpose){
  String hash=digest(raw);
  var invalid=new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID id=db.queryForList("select id from users where id=(select user_id from verification_tokens where digest=? and purpose=?) and account_state=? for update",
      UUID.class,hash,purpose,purpose.equals("RESET")?"ACTIVE":"PENDING").stream().findFirst().orElseThrow(()->invalid);
  if(db.update("delete from verification_tokens where user_id=? and purpose=? and digest=? and expires_at>current_timestamp",id,purpose,hash)!=1)throw invalid;
  return id;
 }

 @PostMapping("/verify") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void verify(@RequestBody @Valid Code code){
  db.update("update users set account_state='ACTIVE',verified_at=current_timestamp where id=?",consume(code.token,"VERIFY"));
 }

 @PostMapping("/reset") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
 void reset(@RequestBody @Valid Reset reset){
  if(reset.password.getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID id=consume(reset.token,"RESET");
  db.update("update users set password_hash=? where id=?",encoder.encode(reset.password),id);
  db.update("delete from sessions where user_id=?",id);
 }
}
