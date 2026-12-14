package dev.careerflow;

import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootApplication
public class CareerFlow {
 public static void main(String[] args){ SpringApplication.run(CareerFlow.class,args); }
 @Bean BCryptPasswordEncoder encoder(){ return new BCryptPasswordEncoder(12); }
 @Bean UserDetailsService users(JdbcTemplate db){
  return email -> db.query("select email,password_hash,account_state from users where email=?",
    (r,i)->User.withUsername(r.getString(1)).password(r.getString(2)).roles("USER")
     .disabled(!"ACTIVE".equals(r.getString(3))).build(),email.trim().toLowerCase(Locale.ROOT))
    .stream().findFirst().orElseThrow(()->new UsernameNotFoundException("Invalid credentials"));
 }
 @Bean SecurityFilterChain security(HttpSecurity http, LoginSessions sessions,LoginThrottle throttle,SocialLogin social) throws Exception {
  social.configure(http);
  http.headers(h->h
   .contentSecurityPolicy(c->c.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; object-src 'none'; base-uri 'none'; frame-ancestors 'none'"))
   .referrerPolicy(r->r.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)));
  http.addFilterBefore(throttle.filter(),org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
  return http.addFilterBefore(sessions.guard(),org.springframework.security.web.access.intercept.AuthorizationFilter.class).authorizeHttpRequests(registry->registry
    .requestMatchers("/","/index.html","/sw.js","/offline.html","/manifest.webmanifest","/assets/**","/api/v1/csrf","/api/v1/auth/providers","/api/v1/sessions/challenge","/oauth2/authorization/*","/login/oauth2/code/*","/api/v1/auth/register","/api/v1/auth/verify","/api/v1/auth/resend","/api/v1/auth/forgot","/api/v1/auth/reset","/health/live","/health/ready","/error").permitAll()
    .anyRequest().hasRole("USER"))
   .formLogin(login->login.loginProcessingUrl("/api/v1/auth/login").usernameParameter("email")
    .successHandler(sessions::login)
    .failureHandler((req,res,e)->res.setStatus(401)))
   .logout(out->out.logoutUrl("/api/v1/auth/logout").addLogoutHandler(sessions::logout).logoutSuccessHandler((req,res,a)->res.setStatus(204)))
   .exceptionHandling(ex->ex.authenticationEntryPoint((req,res,e)->res.setStatus(401)))
   .build();
 }
}
