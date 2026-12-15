package dev.careerflow;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class GoogleAccounts {
 private final JdbcTemplate db;
 private final BCryptPasswordEncoder encoder;
 private final HostedMail mail;
 GoogleAccounts(JdbcTemplate db,BCryptPasswordEncoder encoder,HostedMail mail){
  this.db=db;this.encoder=encoder;this.mail=mail;
 }

 // Only called with the Google ID token validated by Spring's OIDC login filter.
 @Transactional
 public String create(OidcIdToken token){
  if(!mail.enabled() || !Boolean.TRUE.equals(token.getClaimAsBoolean("email_verified")))return null;
  String email=Objects.toString(token.getClaimAsString("email"),"").strip().toLowerCase(Locale.ROOT);
  String subject=token.getSubject();
  if(subject==null||subject.isBlank()||subject.length()>255||email.length()>254||
     !email.matches("[^@\\s]+@[^@\\s]+") ||
     (!email.endsWith("@gmail.com") && !email.substring(email.indexOf('@')+1).equalsIgnoreCase(token.getClaimAsString("hd"))))
   return null;
  // An existing email must be linked from a signed-in account with password proof.
  if(db.queryForObject("select count(*) from users where email=?",Integer.class,email)>0)return null;
  String name=Objects.toString(token.getClaimAsString("name"),"").strip();
  if(name.isEmpty()||name.length()>80)name="CareerFlow member";
  UUID id=UUID.randomUUID();
  String randomPassword=Base64.getEncoder().encodeToString(FactorService.random(32));
  db.update("insert into users(id,email,password_hash,account_state,verified_at) values(?,?,?,'ACTIVE',current_timestamp)",
    id,email,encoder.encode(randomPassword));
  db.update("insert into profiles(user_id,display_name) values(?,?)",id,name);
  db.update("insert into oauth_accounts(user_id,provider,subject) values(?,'google',?)",id,subject);
  return email;
 }
}
