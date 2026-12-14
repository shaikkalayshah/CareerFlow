package dev.careerflow;

import java.util.*;
import java.util.regex.Pattern;

/** Offline coaching rules. No network, inferred biography or automatic sending. */
final class CareerGuide {
 record Context(String role,String company,String skills,String required,String resume,String metrics,String exercise){}
 record Reply(String text,List<String> questions){}
 static final Set<String> TASKS=Set.of("ask","roadmap","gap","search","insight","cover","recruiter","followup",
  "resume","summary","bullet","questions","mock","voice","answer");
 private static String or(String value,String fallback){return value==null||value.isBlank()?fallback:value.strip();}
 private static String first(String list){return list.split("[,;\\r\\n]",2)[0].strip();}
 static String intent(String text){
  String q=text.toLowerCase(Locale.ROOT);
  if(q.contains("cover letter"))return "cover";
  if(q.contains("follow up")||q.contains("follow-up"))return "followup";
  if(q.contains("recruiter"))return "recruiter";
  if(q.contains("bullet"))return "bullet";
  if(q.contains("summary"))return "summary";
  if(q.contains("resume")||q.contains("résumé"))return "resume";
  if(q.contains("interview")||q.contains("question"))return "questions";
  if(q.contains("gap")||q.contains("missing"))return "gap";
  if(q.contains("progress")||q.contains("insight"))return "insight";
  if(q.contains("roadmap")||q.contains("learn")||q.contains("plan"))return "roadmap";
  if(q.contains("job")||q.contains("search")||q.contains("apply"))return "search";
  return "help";
 }
 static Reply respond(String task,String prompt,Context c){
  String role=or(c.role,"[target role]"),company=or(c.company,"[company]");
  String needed=or(c.required,JobMatch.skills(prompt));
  String evidence=c.resume==null?or(c.skills,""):c.resume;
  var comparison=Resumes.compare(evidence,needed);
  String shared=String.join(", ",comparison.matched()),missing=String.join(", ",comparison.missing());
  String skill=first(or(missing,or(needed,or(c.skills,"a core skill for the role"))));
  String exercise=or(c.exercise,"Build a small example using "+skill+" and explain how you checked it.");
  String gap=needed.isBlank()?"Choose an application with required skills or describe the job and its tools.":
   !comparison.readable()?"Skills to check: "+needed+". Select a profile or a text-based resume to compare.":
   "Mentioned: "+or(shared,"none")+".\nNot found in "+(c.resume==null?"your skills":"the resume")+": "+or(missing,"none")+
   ".\nThis checks wording only. A missing term does not prove a missing skill.";
  String topic=role.equals("[target role]")?"your target role":role;
  var questions=List.of("Which experience best prepares you for "+topic+"? Describe one specific example.",
    "Tell me about a challenge involving "+skill+". What did you personally do and how did you check the outcome?",
    "Describe a time you changed your approach after receiving feedback. What was the result?");
  if(task.equals("mock")||task.equals("voice"))return new Reply("Practice for "+topic+
    ". Use real examples. Submit one written response per question for a STAR structure check.",questions);
  String answer=switch(task.equals("ask")?intent(prompt):task){
   case "roadmap" -> "Four-week plan for "+topic+"\n\nWeek 1 · Choose one task involving "+skill+
    ". Read the relevant reference and reproduce one example without copying.\nWeek 2 · "+exercise+
    "\nWeek 3 · Turn the example into a small project. Include a README, tests and one limitation.\nWeek 4 · Practice a two-minute walkthrough, then match the project to three suitable openings.\n\n"+resource(skill);
   case "search" -> "Search for “"+topic+"” with “"+skill+"”. Check location eligibility and level before applying.\n\n"+
    "1. Save three suitable roles and compare their requirements.\n2. Pick one and tailor a real project example to its most important requirement.\n"+
    "3. Record the submission, source and follow-up date. Compare interview rates by source in Analytics once you have enough submissions.";
   case "gap" -> gap+"\n\nNext practice: "+exercise+"\n"+resource(skill);
   case "insight" -> or(c.metrics,"Select application metrics for a personal progress summary. You can also open Analytics to compare your application sources.");
   case "cover" -> "Dear Hiring Team,\n\nI am interested in the "+role+" position at "+company+
    ". [Explain one specific reason this role interests you.]\n\nIn [real project or experience], I [your contribution]. [Describe a verified outcome and how it relates to the opening.]"+
    "\n\nI would welcome the opportunity to discuss the role and the team's priorities.\n\nKind regards,\n[Your name]";
   case "recruiter" -> "Hello [recruiter name],\n\nI am interested in the "+role+" opening at "+company+
    ". [Add one relevant, verifiable example.] Could you share the team's priorities for this role and the best way to apply?\n\nThank you,\n[Your name]";
   case "followup" -> "Hello [contact name],\n\nI wanted to follow up regarding the "+role+" position at "+company+
    ". I remain interested and would appreciate any updates on the next steps. Please let me know if I can provide further information.\n\nThank you,\n[Your name]";
   case "summary" -> "Targeting "+topic+". [Describe your current background.] "+
    (shared.isBlank()?"[Name a demonstrated skill.]":"[Give evidence for a relevant skill such as "+first(shared)+".]")+
    " [Finish with a verified outcome or project goal.]";
   case "bullet" -> "[Action verb] [specific feature or task] using [tool you actually used] to [purpose]. [Add a verified result or how you tested it.]"+
    (prompt.isBlank()?"":"\n\nYour starting point: "+prompt.strip())+
    "\n\nKeep the action yours and omit any metric you cannot support.";
   case "questions" -> "Practice questions for "+topic+"\n\n1. "+questions.get(0)+"\n2. "+questions.get(1)+"\n3. "+questions.get(2)+
    "\n4. "+exercise+"\n5. How would you explain a trade-off in that choice to a nontechnical teammate?";
   case "resume" -> resume(c.resume==null?prompt:c.resume,gap,topic);
   default -> "I can match a request to a local guide. Try “Plan a Java learning roadmap”, “Check my skill gaps” or “Draft a follow-up”. For other tasks, use the task selector.";
  };
  return new Reply(answer,List.of());
 }
 private static String resource(String skill){
  String s=skill.toLowerCase(Locale.ROOT);
  if(s.contains("spring"))return "Learning resource: Spring Guides. Start with Building a RESTful Web Service.";
  if(s.equals("java"))return "Learning resource: dev.java Learn. Practice collections, exceptions and unit tests.";
  if(s.contains("sql"))return "Learning resource: the PostgreSQL tutorial. Practice joins and aggregation on a small sample.";
  if(s.contains("react"))return "Learning resource: React Learn. Start with state, props and rendering lists.";
  if(s.equals("python"))return "Learning resource: the Python tutorial. Practice functions, iterators and dictionaries.";
  return "Learning resource: use the official documentation for the tool, then try the closest topic under Preparation.";
 }
 private static String resume(String text,String gap,String role){
  if(text==null||text.isBlank())return "Select a text-based resume or paste a section to check. Scans without selectable text cannot be analyzed.";
  var checks=new ArrayList<String>();
  if(!Pattern.compile("(?i)\\b(experience|projects|employment)\\b").matcher(text).find())
   checks.add("Consider a clear Projects or Experience heading.");
  if(Pattern.compile("(?i)\\b(\\p{L}+)\\s+\\1\\b").matcher(text).find())
   checks.add("Check for repeated adjacent words.");
  if(Arrays.stream(text.split("[.!?\\n]")).anyMatch(s->s.strip().split("\\s+").length>35))
   checks.add("Split long sentences into shorter action and result statements.");
  checks.add("Move a relevant example for "+role+" near the top. Use consistent tense and bullet punctuation.");
  checks.add("Review the PDF preview for alignment and page breaks. These rules only inspect text.");
  return "Resume review\n\n• "+String.join("\n• ",checks)+"\n\n"+gap;
 }
 static String star(String input){
  var signals=new LinkedHashMap<String,String>();
  signals.put("Situation","situation|during|while|when|project|team|context");
  signals.put("Task","task|goal|needed|responsible|assigned|objective|had to");
  signals.put("Action","action|i (?:built|implemented|tested|designed|wrote|created|changed|fixed|analyzed|analysed|worked|used|led|reviewed|proposed|decided)");
  signals.put("Result","result|outcome|improved|reduced|increased|completed|learned|delivered|resolved|as a result");
  var hits=new ArrayList<String>();var misses=new ArrayList<String>();
  signals.forEach((name,pattern)->{
   var match=Pattern.compile("(?i)\\b(?:"+pattern+")\\b").matcher(input);
   if(match.find())hits.add(name+" (“"+match.group()+"”)");else misses.add(name);
  });
  var hints=Map.of("Situation","Set the scene in one sentence.","Task","Explain your responsibility or goal.",
   "Action","Describe the concrete step you took using “I”.","Result","Give a verified outcome or lesson.");
  return "STAR structure · "+hits.size()+"/4 signals ("+(hits.size()*25)+"%)\n"+
    "Detected: "+or(String.join(", ",hits),"none")+".\n"+
    (misses.isEmpty()?"Review whether the example answers the question and separates your work from the team's.":
      "Practice next: "+String.join(" ",misses.stream().map(hints::get).toList()))+
    "\n\nWord cues only. This cannot check truth, technical accuracy, delivery or hiring suitability.";
 }
}
