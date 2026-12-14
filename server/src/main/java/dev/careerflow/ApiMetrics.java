package dev.careerflow;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class ApiMetrics extends OncePerRequestFilter {
 private final JdbcTemplate db;
 private final LongAdder calls=new LongAdder(),errors=new LongAdder(),elapsed=new LongAdder(),unlogged=new LongAdder();
 final LongAdder feedCalls=new LongAdder();
 ApiMetrics(JdbcTemplate db){this.db=db;}
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
    throws ServletException,IOException{
  if(!req.getRequestURI().startsWith("/api/")){chain.doFilter(req,res);return;}
  long start=System.nanoTime();
  boolean done=false;
  try{chain.doFilter(req,res);done=true;}
  finally{
   calls.increment();elapsed.add(System.nanoTime()-start);
   if(!done||res.getStatus()>=500){errors.increment();unlogged.increment();}
  }
 }
 Map<String,Long> snapshot(){
  return Map.of("requests",calls.sum(),"errors",errors.sum(),"meanMs",elapsed.sum()/Math.max(1,calls.sum())/1000000,
   "feedRequests",feedCalls.sum());
 }
 @Scheduled(fixedDelay=60000,initialDelay=60000)
 void flush(){
  long count=unlogged.sumThenReset();
  if(count>0)db.update("insert into audit_events(action_code,target) values('API_FAILURES',?)",Long.toString(count));
 }
 @Scheduled(fixedDelay=3600000,initialDelay=60000)
 void cleanup(){
  db.update("delete from audit_events where created_at<?",OffsetDateTime.now().minusDays(30));
 }
}
