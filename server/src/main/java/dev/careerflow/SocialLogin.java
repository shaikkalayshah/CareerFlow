package dev.careerflow;

import java.io.IOException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import java.net.URI;
import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.*;
import org.springframework.security.oauth2.client.web.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.web.bind.annotation.*;

@RestController
class SocialLogin {
 record Intent(String provider,UUID user,String digest,long expires){}
 private final Map<String,ClientRegistration> clients=new LinkedHashMap<>();
 private final LoginSessions sessions;
 private final JdbcTemplate db;

 private final GoogleAccounts google;
 SocialLogin(Environment env,LoginSessions sessions,JdbcTemplate db,GoogleAccounts google){
  this.google=google;
  this.db=db;this.sessions=sessions;
  for(String provider:List.of("google","github","linkedin")){
   String prefix=provider.toUpperCase(Locale.ROOT);
   String id=env.getProperty(prefix+"_CLIENT_ID","");
   String secret=env.getProperty(prefix+"_CLIENT_SECRET","");
   if(id.isBlank()||secret.isBlank())continue;
   URI origin=URI.create(env.getRequiredProperty("APP_ORIGIN"));
   if(origin.getHost()==null || origin.getUserInfo()!=null || origin.getFragment()!=null ||
      origin.getQuery()!=null || !origin.getPath().isEmpty() ||
      !("https".equals(origin.getScheme()) || ("http".equals(origin.getScheme()) && "127.0.0.1".equals(origin.getHost()))))
    throw new IllegalArgumentException("Use a fixed HTTPS origin or HTTP loopback without a trailing slash");
   ClientRegistration.Builder builder=switch(provider){
    case "google" -> CommonOAuth2Provider.GOOGLE.getBuilder(provider).scope("openid","profile","email");
    case "github" -> CommonOAuth2Provider.GITHUB.getBuilder(provider).scope("read:user");
    default -> ClientRegistration.withRegistrationId(provider)
      .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
      .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
      .authorizationUri("https://www.linkedin.com/oauth/v2/authorization")
      .tokenUri("https://www.linkedin.com/oauth/v2/accessToken")
      .issuerUri("https://www.linkedin.com")
      .jwkSetUri("https://www.linkedin.com/oauth/openid/jwks")
      .userInfoUri("https://api.linkedin.com/v2/userinfo")
      .userNameAttributeName("sub").clientName("LinkedIn").scope("openid","profile");
   };
   clients.put(provider,builder.clientId(id).clientSecret(secret)
     .redirectUri(origin+"/login/oauth2/code/"+provider).build());
  }
 }

 @GetMapping("/api/v1/auth/providers")
 Set<String> providers(){return clients.keySet();}

 void configure(HttpSecurity http)throws Exception{
  if(clients.isEmpty())return;
  var repository=new InMemoryClientRegistrationRepository(new ArrayList<>(clients.values()));
  var resolver=new DefaultOAuth2AuthorizationRequestResolver(repository,"/oauth2/authorization");
  resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
  http.oauth2Login(o->o.clientRegistrationRepository(repository)
    .authorizedClientRepository(new DiscardTokens())
    .loginPage("/")
    .authorizationEndpoint(a->a.authorizationRequestResolver(resolver))
    .successHandler(this::success)
    .failureHandler((req,res,error)->fail(req,res)));
 }

 private void fail(HttpServletRequest req,HttpServletResponse res)throws IOException{
  LoginSessions.clear(req);
  res.sendRedirect("/#provider-error");
 }

 void success(HttpServletRequest req,HttpServletResponse res,Authentication auth)throws IOException{
  var oauth=(OAuth2AuthenticationToken)auth;
  String provider=oauth.getAuthorizedClientRegistrationId();
  String subject=Objects.toString(oauth.getPrincipal().getAttributes().get(provider.equals("github")?"id":"sub"),"");
  var intent=(Intent)req.getSession().getAttribute("link");
  LoginSessions.clear(req);
  if(subject.isBlank()||subject.length()>255||!clients.containsKey(provider)){fail(req,res);return;}
  if(intent!=null){
   if(!intent.provider.equals(provider)||intent.expires<System.currentTimeMillis()){fail(req,res);return;}
   try{
    int count=db.update("""
     insert into oauth_accounts(user_id,provider,subject)
     select s.user_id,?,? from sessions s join users u on s.user_id=u.id
     where s.user_id=? and s.digest=? and s.pending=false and s.expires_at>current_timestamp and u.account_state='ACTIVE'
     """,provider,subject,intent.user,intent.digest);
    if(count!=1){fail(req,res);return;}
    db.update("delete from sessions where digest=?",intent.digest);
    res.sendRedirect("/#linked");
   }catch(DuplicateKeyException ex){fail(req,res);}
   return;
  }
  var emails=db.queryForList("""
   select u.email from users u join oauth_accounts a on u.id=a.user_id
   where a.provider=? and a.subject=? and u.account_state='ACTIVE'
   """,String.class,provider,subject);
  String email=emails.isEmpty()?null:emails.getFirst();
  if(email==null && provider.equals("google") && oauth.getPrincipal() instanceof OidcUser oidc &&
     subject.equals(oidc.getIdToken().getSubject())){
   try{email=google.create(oidc.getIdToken());}
   catch(DuplicateKeyException conflict){fail(req,res);return;}
  }
  if(email==null){fail(req,res);return;}
  boolean challenge=sessions.start(req,res,email);
  res.sendRedirect(challenge?"/#challenge":"/");
 }

 // Authentication only. No provider token is needed after the callback.
 private static final class DiscardTokens implements OAuth2AuthorizedClientRepository {
  public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String id,Authentication principal,HttpServletRequest request){return null;}
  public void saveAuthorizedClient(OAuth2AuthorizedClient c,Authentication principal,HttpServletRequest req,HttpServletResponse res){}
  public void removeAuthorizedClient(String id,Authentication principal,HttpServletRequest req,HttpServletResponse res){}
 }
}
