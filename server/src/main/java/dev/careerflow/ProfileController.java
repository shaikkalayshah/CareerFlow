package dev.careerflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.*;
import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;
import java.time.ZoneId;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me")
class ProfileController {
 private final JdbcTemplate db;
 ProfileController(JdbcTemplate db){this.db=db;}

 record Profile(@NotBlank @Size(max=80) String name,@NotNull @Size(max=800) String skills,
   @NotBlank @Size(max=120) String preferredRole,@Min(1) int weeklyGoal,
   @NotBlank @Size(max=64) String timezone,@NotNull @Pattern(regexp="INR|USD|GBP|EUR") String currency,
   @Pattern(regexp="light|dark|system") String theme,
   @Pattern(regexp="[0-9 +().-]{0,32}") String phone,@Size(max=160) String location,
   @Size(max=1500) String education,@Size(max=1500) String qualifications,@Size(max=3000) String experience,
   @Size(max=600) String preferredLocations,@PositiveOrZero @Digits(integer=13,fraction=2) BigDecimal expectedSalary,
   @Size(max=80) String employmentStatus,@Size(max=500) String github,@Size(max=500) String linkedin,
   @Size(max=500) String portfolio,@Size(max=400000) String photo){}

 private static ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.BAD_REQUEST);}
 private static String link(String value,String domain){
  if(value==null||value.isBlank())return null;
  try{
   URI uri=URI.create(value);
   String host=uri.getHost();
   if(!"https".equalsIgnoreCase(uri.getScheme())||host==null||uri.getUserInfo()!=null)throw invalid();
   if(domain!=null&&!host.equalsIgnoreCase(domain)&&!host.equalsIgnoreCase("www."+domain))throw invalid();
   return value;
  }catch(IllegalArgumentException e){throw invalid();}
 }

 // Decode bounded PNG pixels and discard metadata before storing a private avatar.
 static String photo(String value){
  if(value==null||value.isBlank())return null;
  String prefix="data:image/png;base64,";
  if(!value.startsWith(prefix))throw invalid();
  var reader=ImageIO.getImageReadersByFormatName("png").next();
  try(var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(
       Base64.getDecoder().decode(value.substring(prefix.length()))))){
   reader.setInput(input,true,true);
   int w=reader.getWidth(0),h=reader.getHeight(0);
   if(w<1||h<1||w>256||h>256)throw invalid();
   var pixels=reader.read(0);
   var out=new ByteArrayOutputStream();
   ImageIO.write(pixels,"png",out);
   if(out.size()>290000)throw invalid();
   return prefix+Base64.getEncoder().encodeToString(out.toByteArray());
  }catch(IOException|IllegalArgumentException e){throw invalid();}
  finally{reader.dispose();}
 }

 @GetMapping
 Map<String,Object> me(Principal p){
  return db.queryForMap("""
   select email,display_name as name,skills,preferred_role as "preferredRole",weekly_goal as "weeklyGoal",
   timezone,currency,onboarded,theme,phone,location,education,qualifications,experience,
   preferred_locations as "preferredLocations",expected_salary as "expectedSalary",
   employment_status as "employmentStatus",github,linkedin,portfolio,photo
   from profiles join users on user_id=id where email=?
   """,p.getName());
 }

 @PutMapping @Transactional
 Map<String,Object> save(Principal p,@Valid @RequestBody Profile v){
  if(!ZoneId.getAvailableZoneIds().contains(v.timezone))throw invalid();
  db.update("""
   update profiles set display_name=?,skills=?,preferred_role=?,weekly_goal=?,timezone=?,currency=?,onboarded=true,
    theme=?,phone=?,location=?,education=?,qualifications=?,experience=?,preferred_locations=?,
    expected_salary=?,employment_status=?,github=?,linkedin=?,portfolio=?,photo=?
    where user_id=(select id from users where email=?)
   """,v.name.trim(),v.skills,v.preferredRole.trim(),v.weeklyGoal,v.timezone,v.currency,
   Objects.requireNonNullElse(v.theme,"system"),v.phone,v.location,v.education,v.qualifications,v.experience,
   v.preferredLocations,v.expectedSalary,v.employmentStatus,link(v.github,"github.com"),
   link(v.linkedin,"linkedin.com"),link(v.portfolio,null),photo(v.photo),p.getName());
  return me(p);
 }
}
