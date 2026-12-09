package com.briefready.project;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.sql.SQLException;
import java.util.*;
@RestController
@RequestMapping("/api/v1/projects")
@ConditionalOnProperty(name="briefready.projects.enabled",havingValue="true")
public class CollaborationController {
 private final CollaborationRepository repo;private final AccountService accounts;
 public CollaborationController(CollaborationRepository repo,AccountService accounts){this.repo=repo;this.accounts=accounts;}
 private UUID actor(String key)throws SQLException{return accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null);}
 public record Grant(String email){}
 public record Vote(long version,String decision,String comment){}
 @GetMapping("/review-inbox")
 public List<CollaborationRepository.Review> inbox(@RequestHeader(value="Authorization",required=false) String key)throws SQLException{return repo.inbox(actor(key));}
 @GetMapping("/{id}/members")
 public List<CollaborationRepository.Member> members(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id)throws SQLException{return repo.members(actor(key),id);}
 @PostMapping("/{id}/members") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void grant(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,@RequestBody Grant body)throws SQLException{if(!repo.grant(actor(key),id,body.email()))throw new ResponseStatusException(HttpStatus.CONFLICT);}
 @DeleteMapping("/{id}/members/{member}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void revoke(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,@PathVariable UUID member)throws SQLException{if(!repo.revoke(actor(key),id,member))throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
 @PostMapping("/{id}/decisions") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void decide(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,@RequestBody Vote body)throws SQLException{if(!repo.decide(actor(key),id,body.version(),body.decision(),body.comment()))throw new ResponseStatusException(HttpStatus.CONFLICT);}
 @GetMapping("/{id}/decisions")
 public List<CollaborationRepository.Decision> decisions(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id)throws SQLException{return repo.decisions(actor(key),id);}
 @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST) public void invalid(){}
}
