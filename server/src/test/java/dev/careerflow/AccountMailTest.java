package dev.careerflow;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AccountMailTest {
 @Test void localDelivery(@TempDir Path home) throws Exception {
  var env=new MockEnvironment().withProperty("user.home",home.toString()).withProperty("server.address","127.0.0.1");
  env.setActiveProfiles("local");
  new AccountMail(env,org.mockito.Mockito.mock(HostedMail.class)).deliver("mail@example.test","VERIFY","sample-code");
  try(var files=Files.list(home.resolve(".careerflow/mail"))){
   assertEquals("To: mail@example.test\nAction: VERIFY\nCode: sample-code\n",Files.readString(files.findFirst().orElseThrow()));
  }
 }
 @Test void refusesNonLocalDelivery(){
  var env=new MockEnvironment().withProperty("server.address","127.0.0.1");
  var mail=new AccountMail(env,org.mockito.Mockito.mock(HostedMail.class));
  assertThrows(ResponseStatusException.class,mail::requireConfigured);
  env.setActiveProfiles("local","production");
  assertThrows(ResponseStatusException.class,mail::requireConfigured);
  env.setActiveProfiles("local");
  env.setProperty("server.address","0.0.0.0");
  assertThrows(ResponseStatusException.class,mail::requireConfigured);
 }
}
