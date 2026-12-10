package com.briefready.project;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.Semaphore;

@RestController
@RequestMapping("/api/v1/accounts")
@ConditionalOnProperty(name="briefready.projects.enabled",havingValue="true")
public class AccountController {
 private final AccountService accounts;
 private final boolean registration;
 private final Semaphore capacity=new Semaphore(2);
 public AccountController(AccountService accounts,@Value("${briefready.accounts.registration-enabled:false}") boolean registration){this.accounts=accounts;this.registration=registration;}
 public record Credentials(String email,String password){}
 @PostMapping("/register") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void register(@RequestBody Credentials c)throws SQLException{
  if(!registration)throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  try{accounts.register(c.email(),c.password());}finally{capacity.release();}
 }
 @PostMapping("/login")
 public ResponseEntity<Map<String,String>> login(@RequestBody Credentials c)throws SQLException{
  if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  try{return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("token",accounts.login(c.email(),c.password())));}finally{capacity.release();}
 }
 public record PasswordChange(String currentPassword,String newPassword){}
 @PostMapping("/password") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void changePassword(@RequestHeader(value="Authorization",required=false) String header,@RequestBody PasswordChange change)throws SQLException{
  if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  try{accounts.changePassword(WorkspaceAuthorization.token(header),change.currentPassword(),change.newPassword());}finally{capacity.release();}
 }
 public record AccountDeletion(String currentPassword,String confirmation){}
 @PostMapping("/delete") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void deleteAccount(@RequestHeader(value="Authorization",required=false) String header,@RequestBody AccountDeletion request)throws SQLException{
  if(!"DELETE".equals(request.confirmation()))throw new IllegalArgumentException();
  if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  try{accounts.deleteAccount(WorkspaceAuthorization.token(header),request.currentPassword());}finally{capacity.release();}
 }
 @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void logout(@RequestHeader(value="Authorization",required=false) String header)throws SQLException{accounts.logout(WorkspaceAuthorization.token(header));}
}
