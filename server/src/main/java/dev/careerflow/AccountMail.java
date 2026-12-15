package dev.careerflow;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Local development mailbox only. Never expose this directory over HTTP. */
@Component
class AccountMail {
 private final Environment env;
 AccountMail(Environment env){this.env=env;}
 boolean configured(){
  return env.matchesProfiles("local & !production & !prod") &&
     "127.0.0.1".equals(env.getProperty("server.address"));
 }
 void requireConfigured(){
  if(!configured())
   throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
 }
 void deliver(String email,String purpose,String token){
  requireConfigured();
  var folder=Path.of(env.getRequiredProperty("user.home"),".careerflow","mail");
  try{
   Files.createDirectories(folder);
   if(Files.getFileStore(folder).supportsFileAttributeView("posix"))
    Files.setPosixFilePermissions(folder,java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
   Files.writeString(folder.resolve(UUID.randomUUID()+".txt"),
    "To: "+email+"\nAction: "+purpose+"\nCode: "+token+"\n",StandardOpenOption.CREATE_NEW);
  }catch(IOException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);}
 }
 void preview(UUID id,String body){
  requireConfigured();
  var folder=Path.of(env.getRequiredProperty("user.home"),".careerflow","mail","previews");
  try{
   Files.createDirectories(folder);
   if(Files.getFileStore(folder).supportsFileAttributeView("posix"))
    Files.setPosixFilePermissions(folder,java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
   Files.writeString(folder.resolve(id+".txt"),"CareerFlow reminder\n"+body,StandardOpenOption.CREATE_NEW);
  }catch(FileAlreadyExistsException duplicate){ /* idempotent retry */ }
  catch(IOException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);}
 }
}
