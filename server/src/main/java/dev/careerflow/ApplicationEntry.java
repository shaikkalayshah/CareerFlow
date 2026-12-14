package dev.careerflow;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record ApplicationEntry(
 @NotBlank @Size(max=160) String companyName,
 @NotBlank @Size(max=180) String jobTitle,
 @NotBlank String status,
 @Size(max=120) String reference, LocalDate submittedOn,
 @Size(max=160) String location,@Size(max=5000) String notes,
 @Size(max=30000) String description,@Size(max=1500) String requiredSkills,
 @Size(max=2000) String postingUrl,@Size(max=2000) String companyWebsite,
 LocalDate deadline,@Pattern(regexp="Remote|Hybrid|On-site") String workMode,
 @Size(max=60) String employmentType,@Size(max=200) String experience,
 @Digits(integer=13,fraction=2) @PositiveOrZero BigDecimal salaryMin,
 @Digits(integer=13,fraction=2) @PositiveOrZero BigDecimal salaryMax,
 @Pattern(regexp="INR|USD|EUR|GBP") String currency,
 @Size(max=160) String recruiterName,@Email @Size(max=254) String recruiterEmail,
 @Pattern(regexp="[0-9 +().-]{0,40}") String recruiterPhone,
 @Size(max=140) String source,@Size(max=120) String resumeVersion,
 @Pattern(regexp="Low|Medium|High") String priority,LocalDate followUp,
 @Min(1) @Max(5) Integer rating,@Size(max=500) String tags,LocalDate firstResponseOn
){
 static final List<String> STATES=List.of("Saved","Applied","Under Review","Shortlisted","Assessment",
  "Interview","HR Discussion","Offer Received","Offer Accepted","Joined","Rejected","Withdrawn",
  "On Hold","Offer Declined","No Response");

 static final String[] FIELDS=Arrays.stream(ApplicationEntry.class.getRecordComponents())
   .map(c->c.getName()).toArray(String[]::new);
 // The field order is also the canonical CSV schema. No client input becomes SQL.
 static final String[] COLUMNS=("company title status reference_code submitted_on location notes description "+
  "required_skills posting_url company_website deadline work_mode employment_type experience salary_min "+
  "salary_max currency recruiter_name recruiter_email recruiter_phone application_source resume_version "+
  "priority follow_up rating tags first_response_on").split(" ");
 static final String SELECT;
 static final String WRITE;
 static {
  if(COLUMNS.length!=FIELDS.length)throw new IllegalStateException("Application schema mismatch");
  var read=new StringJoiner(",");var write=new StringJoiner(",");
  for(int i=0;i<FIELDS.length;i++){
   read.add(COLUMNS[i]+" as \""+FIELDS[i]+"\"");
   write.add(COLUMNS[i]+"=?");
  }
  SELECT="select id,revision,sample,modified_at as \"modifiedAt\",deleted_at as \"deletedAt\","+read+
     " from applications where user_id=?";
  WRITE=write.toString();
 }
 private static boolean web(String url){
  if(url==null||url.isBlank())return true;
  try{
   var uri=URI.create(url.trim());
   return uri.getHost()!=null && uri.getUserInfo()==null &&
     ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()));
  }catch(IllegalArgumentException e){return false;}
 }

 String issue(LocalDate today){
  if(firstResponseOn!=null&&(submittedOn==null||firstResponseOn.isBefore(submittedOn)||firstResponseOn.isAfter(today)))
   return "Enter an application date and a first response between submission and today";
  if(!STATES.contains(status))return "Unknown application status";
  if(!web(postingUrl)||!web(companyWebsite))return "Enter a valid HTTP or HTTPS URL";
  if(salaryMin!=null&&salaryMax!=null&&salaryMin.compareTo(salaryMax)>0)return "Maximum salary is below minimum";
  return null;
 }

 Map<String,Object> values(LocalDate today,String defaultCurrency){
  if(issue(today)!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var row=new LinkedHashMap<String,Object>();
  try{
   for(var c:ApplicationEntry.class.getRecordComponents()){
    Object value=c.getAccessor().invoke(this);
    if(value instanceof String s){
     if(s.indexOf(0)>=0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
     value=s.isBlank()?null:s.strip();
    }
    row.put(c.getName(),value);
   }
  }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
  if(row.get("reference")!=null)row.put("reference",reference.strip().toUpperCase(Locale.ROOT));
  if(!status.equals("Saved")&&submittedOn==null)row.put("submittedOn",today);
  if(currency==null&&(salaryMin!=null||salaryMax!=null))row.put("currency",defaultCurrency);
  return row;
 }
}
