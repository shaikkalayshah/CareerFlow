package dev.careerflow;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class RoundCalendar {
 private static final DateTimeFormatter UTC=DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'",Locale.ROOT).withZone(ZoneOffset.UTC);
 static Instant instant(Object date){
  if(date instanceof java.util.Date d)return d.toInstant();
  return ((OffsetDateTime)date).toInstant();
 }
 private static String escape(Object value){
  return Objects.toString(value,"").replace("\\","\\\\").replace("\r","").replace("\n","\\n").replace(",","\\,").replace(";","\\;");
 }
 // RFC 5545 limits physical lines to 75 octets. Preserve UTF-8 code points.
 private static void line(StringBuilder out,String value){
  int bytes=0;
  for(int cp:value.codePoints().toArray()){
   String part=Character.toString(cp);
   int size=part.getBytes(StandardCharsets.UTF_8).length;
   if(bytes+size>75){out.append("\r\n ");bytes=1;}
   out.append(part);bytes+=size;
  }
  out.append("\r\n");
 }
 static String render(Map<String,Object> row){
  var start=instant(row.get("startsAt"));
  var end=start.plusSeconds(60L*(int)row.get("duration"));
  var out=new StringBuilder();
  for(String s:List.of("BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//CareerFlow//Rounds//EN","BEGIN:VEVENT",
    "UID:"+row.get("id")+"@careerflow.invalid","SEQUENCE:"+row.get("revision"),
    "DTSTAMP:"+UTC.format(instant(row.get("modifiedAt"))),"DTSTART:"+UTC.format(start),"DTEND:"+UTC.format(end),
    "STATUS:"+("Cancelled".equals(row.get("state"))?"CANCELLED":"CONFIRMED"),
    "SUMMARY:"+escape(Objects.requireNonNullElse(row.get("customTitle"),row.get("kind")))+" - "+escape(row.get("company"))+" - "+escape(row.get("title")),
    "LOCATION:"+escape(row.get("venue")),"DESCRIPTION:"+escape(row.get("meetingUrl")),"END:VEVENT","END:VCALENDAR"))line(out,s);
  return out.toString();
 }
}
