package com.briefready.project;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PROJECT_TEST_JDBC_URL",matches=".+")
class ProjectRepositoryIntegrationTest {
 @Test void persistsAndIsolatesProjects() throws Exception {
  var ds=new PGSimpleDataSource();
  ds.setURL(System.getenv("PROJECT_TEST_JDBC_URL"));
  ds.setUser(System.getenv("PROJECT_TEST_USERNAME"));
  ds.setPassword(System.getenv("PROJECT_TEST_PASSWORD"));
  try(var in=getClass().getResourceAsStream("/db/migration/V1__projects.sql");var c=ds.getConnection();var s=c.createStatement()){
   s.execute(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
  }
  ProjectMigrations.apply(ds);
  ProjectMigrations.apply(ds);
  try(var c=ds.getConnection();var q=c.createStatement();var r=q.executeQuery("SELECT count(*) FROM briefready.briefready_schema_history WHERE version=1")){
   assertTrue(r.next());assertEquals(1,r.getInt(1));
  }
  var config=new com.zaxxer.hikari.HikariConfig();
  config.setDataSource(ds);config.setMaximumPoolSize(2);config.setMinimumIdle(0);config.setConnectionTimeout(1000);
  try(var pool=new com.zaxxer.hikari.HikariDataSource(config)){
   try(var first=pool.getConnection();var second=pool.getConnection()){
    assertThrows(java.sql.SQLTransientConnectionException.class,()->{try(var excess=pool.getConnection()){}});
   }
   try(var recovered=pool.getConnection()){assertTrue(recovered.isValid(2));}
   assertTrue(pool.getHikariPoolMXBean().getTotalConnections()<=2);
  }
  var accounts=new AccountService(ds);
  String email=UUID.randomUUID()+"@example.test";
  accounts.register(email,"integration-password-123");
  String token=accounts.login(email,"integration-password-123");
  UUID account=accounts.authenticate(token);
  assertNotNull(account);
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.changePassword(token,"incorrect-password-123","replacement-password-123"));
  assertEquals(account,accounts.authenticate(token));
  accounts.changePassword(token,"integration-password-123","replacement-password-123");
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.authenticate(token));
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.login(email,"integration-password-123"));
  String replacementToken=accounts.login(email,"replacement-password-123");
  assertEquals(account,accounts.authenticate(replacementToken));
  accounts.logout(replacementToken);
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.authenticate(replacementToken));
  accounts.logout(token);
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.authenticate(token));
  try(var c=ds.getConnection();var q=c.prepareStatement("DELETE FROM briefready_accounts WHERE id=?")){q.setObject(1,account);q.executeUpdate();}
  var repo=new ProjectRepository(ds);
  String ownerEmail=UUID.randomUUID()+"@example.test";
  accounts.register(ownerEmail,"integration-password-123");
  String ownerToken=accounts.login(ownerEmail,"integration-password-123");
  var owner=accounts.authenticate(ownerToken);var other=UUID.randomUUID();
  var disposableEmail=UUID.randomUUID()+"@example.test";
  accounts.register(disposableEmail,"integration-password-123");
  var disposableToken=accounts.login(disposableEmail,"integration-password-123");
  var disposable=accounts.authenticate(disposableToken);
  var doomed=repo.create(disposable,"Delete account test");
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.deleteAccount(disposableToken,"incorrect-password-123"));
  assertTrue(repo.find(disposable,doomed.id()).isPresent());
  accounts.deleteAccount(disposableToken,"integration-password-123");
  assertTrue(repo.find(disposable,doomed.id()).isEmpty());
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.authenticate(disposableToken));
  assertThrows(java.sql.SQLException.class,()->repo.create(disposable,"Orphan"));
  var atomic=repo.create(owner,"Atomic project","Initial request","Initial answer","{\"draft\":null}");
  try {
   var persisted=repo.find(owner,atomic.id()).orElseThrow();
   assertEquals("Initial request",persisted.request());
   assertEquals("Initial answer",persisted.clarification());
   assertEquals("{\"draft\":null}",persisted.reviewState());
   var initialHistory=repo.history(owner,atomic.id(),10,0);
   assertEquals(1,initialHistory.size());
   assertEquals(persisted,initialHistory.get(0));
   assertTrue(repo.find(other,atomic.id()).isEmpty());
  } finally {repo.delete(owner,atomic.id(),atomic.version());}
  var concurrent=repo.create(owner,"Concurrent project");
  try {
   var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
   try {
    var ready=new java.util.concurrent.CountDownLatch(2);
    var start=new java.util.concurrent.CountDownLatch(1);
    java.util.concurrent.Callable<Boolean> write=()->{
     ready.countDown();
     if(!start.await(10,java.util.concurrent.TimeUnit.SECONDS))throw new IllegalStateException("Start timeout");
     return repo.update(owner,concurrent.id(),concurrent.version(),"Concurrent update","Request","",false,"").isPresent();
    };
    var first=pool.submit(write);var second=pool.submit(write);
    assertTrue(ready.await(10,java.util.concurrent.TimeUnit.SECONDS));start.countDown();
    assertNotEquals(first.get(30,java.util.concurrent.TimeUnit.SECONDS),second.get(30,java.util.concurrent.TimeUnit.SECONDS));
    var current=repo.find(owner,concurrent.id()).orElseThrow();
    assertEquals(concurrent.version()+1,current.version());
    assertEquals(2,repo.history(owner,concurrent.id(),10,0).size());
    assertThrows(IllegalArgumentException.class,()->repo.delete(owner,concurrent.id(),-1));
   } finally {pool.shutdownNow();}
  } finally {var current=repo.find(owner,concurrent.id()).orElseThrow();repo.delete(owner,current.id(),current.version());}
  var p=repo.create(owner,"Integration project");
  try {
   assertTrue(repo.find(other,p.id()).isEmpty());
   assertTrue(repo.list(other,false,50,0).isEmpty());
   var saved=repo.update(owner,p.id(),p.version(),"Renamed","Request","Answer",false,"{\"draft\":null}").orElseThrow();
   assertEquals("Request",repo.find(owner,p.id()).orElseThrow().request());
   assertEquals("{\"draft\":null}",saved.reviewState());
   assertTrue(repo.update(owner,p.id(),p.version(),"Stale","","",false,"").isEmpty());
   assertTrue(repo.update(other,p.id(),saved.version(),"Foreign","","",false,"").isEmpty());
   assertFalse(repo.delete(other,p.id(),saved.version()));
   var archived=repo.update(owner,p.id(),saved.version(),saved.name(),saved.request(),saved.clarification(),true,saved.reviewState()).orElseThrow();
   assertTrue(repo.list(owner,false,50,0).isEmpty());
   assertEquals(archived.id(),repo.list(owner,true,50,0).get(0).id());
   var history=repo.history(owner,p.id(),10,0);
   assertEquals(3,history.size());
   assertEquals(archived.version(),history.get(0).version());
   assertEquals("Request",history.get(1).request());
   assertEquals("",history.get(2).request());
   assertTrue(repo.history(other,p.id(),10,0).isEmpty());
   assertEquals(saved.version(),repo.history(owner,p.id(),1,1).get(0).version());
   var collaboration=new CollaborationRepository(ds);
   String reviewerEmail=UUID.randomUUID()+"@example.test";
   accounts.register(reviewerEmail,"integration-password-123");
   UUID reviewer=accounts.authenticate(accounts.login(reviewerEmail,"integration-password-123"));
   try {
    assertFalse(collaboration.grant(other,p.id(),reviewerEmail));
    assertTrue(collaboration.grant(owner,p.id(),reviewerEmail));
    assertEquals(reviewer,collaboration.members(owner,p.id()).get(0).id());
    assertTrue(collaboration.inbox(reviewer).isEmpty());
    var reopened=repo.update(owner,p.id(),archived.version(),archived.name(),archived.request(),archived.clarification(),false,archived.reviewState()).orElseThrow();
    assertEquals(p.id(),collaboration.inbox(reviewer).get(0).projectId());
    assertFalse(collaboration.decide(other,p.id(),reopened.version(),"APPROVED",""));
    assertFalse(collaboration.decide(reviewer,p.id(),archived.version(),"APPROVED",""));
    assertTrue(collaboration.decide(reviewer,p.id(),reopened.version(),"APPROVED","Reviewed"));
    assertFalse(collaboration.decide(reviewer,p.id(),reopened.version(),"REJECTED",""));
    assertEquals(1,collaboration.decisions(owner,p.id()).size());
    assertTrue(collaboration.decisions(other,p.id()).isEmpty());
    assertTrue(collaboration.revoke(owner,p.id(),reviewer));
    assertTrue(collaboration.inbox(reviewer).isEmpty());
    assertTrue(repo.delete(owner,p.id(),reopened.version()));
   } finally {try(var c=ds.getConnection();var q=c.prepareStatement("DELETE FROM briefready_accounts WHERE id=?")){q.setObject(1,reviewer);q.executeUpdate();}}
   assertTrue(repo.history(owner,p.id(),10,0).isEmpty());
   assertTrue(repo.find(owner,p.id()).isEmpty());
  } finally {var remaining=repo.find(owner,p.id());if(remaining.isPresent())repo.delete(owner,p.id(),remaining.get().version());}
 }
}
