package dev.careerflow;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.apache.commons.codec.binary.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class FactorService {
 private static final SecureRandom RANDOM=new SecureRandom();
 private final JdbcTemplate db;
 private final SecretKeySpec key;

 FactorService(JdbcTemplate db,@Value("${CAREERFLOW_MFA_KEY:}") String configured){
  this.db=db;
  byte[] bytes=configured.isBlank()?null:Base64.getDecoder().decode(configured);
  if(bytes!=null && bytes.length!=32)throw new IllegalArgumentException("Expected 32-byte MFA key");
  key=bytes==null?null:new SecretKeySpec(bytes,"AES");
 }
 boolean configured(){return key!=null;}
 boolean enabled(UUID id){
  return db.queryForObject("select count(*) from factors where user_id=?",Integer.class,id)==1;
 }
 static byte[] random(int n){byte[] bytes=new byte[n];RANDOM.nextBytes(bytes);return bytes;}

 // AES-GCM authenticates the account ID along with each secret.
 String protect(UUID id,String value,boolean encrypt){
  if(key==null)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
  try{
   byte[] data=Base64.getDecoder().decode(value);
   byte[] nonce=encrypt?random(12):Arrays.copyOf(data,12);
   Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
   cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,nonce));
   cipher.updateAAD(id.toString().getBytes(StandardCharsets.UTF_8));
   byte[] out=cipher.doFinal(encrypt?data:Arrays.copyOfRange(data,12,data.length));
   if(encrypt)out=ByteBuffer.allocate(12+out.length).put(nonce).put(out).array();
   return Base64.getEncoder().encodeToString(out);
  }catch(GeneralSecurityException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);}
 }

 static String totp(byte[] secret,long step){
  try{
   Mac mac=Mac.getInstance("HmacSHA1");
   mac.init(new SecretKeySpec(secret,"HmacSHA1"));
   byte[] hash=mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
   int offset=hash[hash.length-1]&15;
   int value=ByteBuffer.wrap(hash,offset,4).getInt()&0x7fffffff;
   return String.format(Locale.ROOT,"%06d",value%1000000);
  }catch(GeneralSecurityException e){throw new IllegalStateException(e);}
 }

 private long match(UUID id,String encrypted,String code){
  byte[] secret=Base64.getDecoder().decode(protect(id,encrypted,false));
  long now=Instant.now().getEpochSecond()/30;
  for(long step=now-1;step<=now+1;step++){
   if(MessageDigest.isEqual(totp(secret,step).getBytes(StandardCharsets.US_ASCII),code.getBytes(StandardCharsets.UTF_8)))return step;
  }
  throw invalid();
 }
 static ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.UNAUTHORIZED);}
 record Setup(UUID user,String encrypted,long expires){}
 record Enrollment(Setup setup,String manualKey){}
 Enrollment begin(UUID id){
  if(enabled(id))throw new ResponseStatusException(HttpStatus.CONFLICT);
  byte[] raw=random(20);
  var setup=new Setup(id,protect(id,Base64.getEncoder().encodeToString(raw),true),System.currentTimeMillis()+600000);
  return new Enrollment(setup,new Base32().encodeToString(raw));
 }
 List<String> activate(UUID id,Setup setup,String code){
  if(setup==null || !setup.user.equals(id) || setup.expires<System.currentTimeMillis() || enabled(id))throw invalid();
  long step=match(id,setup.encrypted,code);
  db.update("insert into factors(user_id,secret,last_step) values(?,?,?)",id,setup.encrypted,step);
  var codes=new ArrayList<String>();
  for(int i=0;i<8;i++){
   String value=HexFormat.of().formatHex(random(12));
   db.update("insert into recovery_codes(user_id,digest) values(?,?)",id,AccountAccess.digest(value));
   codes.add(value);
  }
  return codes;
 }
 void check(UUID id,String code){
  if(code.length()==24 && db.update("delete from recovery_codes where user_id=? and digest=?",id,AccountAccess.digest(code))==1)return;
  var secret=db.queryForList("select secret from factors where user_id=?",String.class,id).stream().findFirst().orElseThrow(FactorService::invalid);
  long step=match(id,secret,code);
  if(db.update("update factors set last_step=? where user_id=? and last_step<?",step,id,step)!=1)throw invalid();
 }
}
