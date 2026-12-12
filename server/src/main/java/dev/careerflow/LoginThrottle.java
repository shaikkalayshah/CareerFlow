package dev.careerflow;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
class LoginThrottle {
 private record Window(long until,int count){}
 private final Map<String,Window> windows=new HashMap<>();

 synchronized boolean allow(String key,int limit,long now){
  var previous=windows.get(key);
  if(previous==null||previous.until<=now){
   if(windows.size()>=10000){
    windows.values().removeIf(w->w.until<=now);
    if(windows.size()>=10000)return false;
   }
   windows.put(key,new Window(now+60000,1));
   return true;
  }
  if(previous.count>=limit)return false;
  windows.put(key,new Window(previous.until,previous.count+1));
  return true;
 }
 Filter filter(){
  return (request,response,chain)->{
   var req=(HttpServletRequest)request;
   String path=req.getRequestURI().substring(req.getContextPath().length());
   if("POST".equals(req.getMethod())&&(path.startsWith("/api/v1/auth/")||path.equals("/api/v1/sessions/challenge")||path.startsWith("/api/v1/security/"))){
    long now=System.currentTimeMillis();
    String email=Objects.toString(req.getParameter("email"),"").trim().toLowerCase(Locale.ROOT);
    var session=req.getSession(false);
    boolean limited=!allow("ip:"+AccountAccess.digest(req.getRemoteAddr()),60,now);
    if(path.equals("/api/v1/auth/login"))limited|=!allow("login:"+AccountAccess.digest(email),8,now);
    if(session!=null&&(path.startsWith("/api/v1/security/")||path.endsWith("/challenge")))
     limited|=!allow("session:"+AccountAccess.digest(session.getId()),10,now);
    if(limited){
     var res=(HttpServletResponse)response;
     res.setHeader("Retry-After","60");res.setStatus(429);return;
    }
   }
   chain.doFilter(request,response);
  };
 }
}
