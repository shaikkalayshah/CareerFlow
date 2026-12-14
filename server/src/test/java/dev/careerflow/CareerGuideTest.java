package dev.careerflow;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CareerGuideTest {
 @Test void missingSkillsAreScopedToTheChosenEvidence(){
  var c=new CareerGuide.Context("Developer","Example","Java, SQL","Java, SQL","Projects: Java",null,null);
  var gap=CareerGuide.respond("ask","Check my gaps",c).text();
  assertTrue(gap.contains("Not found in the resume: SQL"));
  assertTrue(gap.contains("PostgreSQL tutorial"));
  assertTrue(CareerGuide.respond("ask","Write a cover letter",c).text().contains("[your contribution]"));
 }
 @Test void mockFeedbackExplainsItsLimits(){
  var c=new CareerGuide.Context(null,null,null,null,null,null,null);
  var questions=CareerGuide.respond("mock","Python",c).questions();
  assertEquals(3,questions.size());
  assertTrue(questions.get(1).contains("Python"));
  assertTrue(CareerGuide.star("Hello").contains("0/4"));
  assertTrue(CareerGuide.star("I built a tool").contains("verified outcome"));
 }
}
