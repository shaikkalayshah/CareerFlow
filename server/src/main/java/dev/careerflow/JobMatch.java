package dev.careerflow;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

final class JobMatch {
 private static final List<String> VOCAB=List.of("Java","Spring Boot","Spring","Hibernate","Kotlin","Swift","Python","Django","Flask","FastAPI",
  "React","Angular","Vue","JavaScript","TypeScript","Next.js","Node.js","Express","HTML","CSS","Tailwind","PHP","Laravel","C++","C#",".NET",
  "Ruby","Rails","Rust","Golang","SQL","MySQL","PostgreSQL","MongoDB","Redis","Spark","Kafka","GraphQL","REST","Docker","Kubernetes",
  "AWS","Azure","GCP","Terraform","Linux","Git","CI/CD","DevOps","Jenkins","Excel","Power BI","Tableau","Pandas","Machine Learning",
  "Figma","Salesforce","SEO","Customer Support","Project Management","Product Management","Selenium","JUnit");
 private static boolean contains(String text,String term){
  return Pattern.compile("(?<![\\p{L}\\p{N}_])"+Pattern.quote(term)+"(?![\\p{L}\\p{N}_+#])",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(text).find();
 }
 static String skills(String text){
  return String.join(", ",VOCAB.stream().filter(s->contains(text,s)).toList());
 }
 private static Set<String> terms(String text){
  Set<String> set=new LinkedHashSet<>();
  for(String term:Objects.toString(text,"").toLowerCase(Locale.ROOT).split("[,;\\r\\n]"))if(!term.isBlank())set.add(term.strip());
  return set;
 }
 record Profile(String skills,String level,String roles,String locations,BigDecimal salary,String currency){}
 record Score(Integer score,int coverage,Map<String,Integer> points,List<String> matched,List<String> missing){}
 static Score score(Profile p,String skills,String level,String title,String location,BigDecimal salary,String currency){
  Map<String,Integer> points=new LinkedHashMap<>();
  var have=terms(p.skills);var required=terms(skills);
  var matched=required.stream().filter(have::contains).toList();
  var missing=required.stream().filter(s->!have.contains(s)).toList();
  int coverage=0;
  if(!required.isEmpty()&&!have.isEmpty()){
   coverage+=45;points.put("Skills",(int)Math.round(45.0*matched.size()/required.size()));
  }
  if(!p.level.isBlank()&&!level.isBlank()&&!level.equalsIgnoreCase("Any")){
   coverage+=20;points.put("Experience",terms(level).contains(p.level.toLowerCase(Locale.ROOT))?20:0);
  }
  var roles=terms(p.roles);
  if(!roles.isEmpty()){
   coverage+=15;points.put("Role",roles.stream().anyMatch(r->contains(title,r))?15:0);
  }
  var locations=terms(p.locations);
  if(!location.isBlank()&&!locations.isEmpty()){
   coverage+=10;points.put("Location",location.equalsIgnoreCase("Anywhere")||locations.stream().anyMatch(r->contains(location,r))?10:0);
  }
  if(p.salary!=null&&salary!=null&&p.currency.equals(currency)){
   coverage+=10;points.put("Salary",salary.compareTo(p.salary)>=0?10:0);
  }
  Integer total=coverage==0?null:points.values().stream().mapToInt(Integer::intValue).sum();
  return new Score(total,coverage,points,matched,missing);
 }
}
