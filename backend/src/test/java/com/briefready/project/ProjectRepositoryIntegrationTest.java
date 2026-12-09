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
  var accounts=new AccountService(ds);
  String email=UUID.randomUUID()+"@example.test";
  accounts.register(email,"integration-password-123");
  String token=accounts.login(email,"integration-password-123");
  UUID account=accounts.authenticate(token);
  assertNotNull(account);
  accounts.logout(token);
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->accounts.authenticate(token));
  try(var c=ds.getConnection();var q=c.prepareStatement("DELETE FROM briefready_accounts WHERE id=?")){q.setObject(1,account);q.executeUpdate();}
  var repo=new ProjectRepository(ds);
  var owner=UUID.randomUUID();var other=UUID.randomUUID();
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
   assertTrue(repo.delete(owner,p.id(),archived.version()));
   assertTrue(repo.history(owner,p.id(),10,0).isEmpty());
   assertTrue(repo.find(owner,p.id()).isEmpty());
  } finally {var remaining=repo.find(owner,p.id());if(remaining.isPresent())repo.delete(owner,p.id(),remaining.get().version());}
 }
}
