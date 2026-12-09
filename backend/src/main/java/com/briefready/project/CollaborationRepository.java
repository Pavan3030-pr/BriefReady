package com.briefready.project;
import javax.sql.DataSource;
import java.sql.*;
import java.util.*;
public final class CollaborationRepository {
 private final DataSource ds;
 public CollaborationRepository(DataSource ds){this.ds=ds;}
 public record Review(UUID projectId,long version,String name,String request,String clarification,String reviewState){}
 public record Decision(long version,UUID reviewerId,String decision,String comment,java.time.Instant decidedAt){}
 public boolean grant(UUID owner,UUID project,String email)throws SQLException{
  if(email==null||email.length()>254)throw new IllegalArgumentException();
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   INSERT INTO briefready_reviewers(project_id,account_id)
   SELECT p.id,a.id FROM briefready_projects p CROSS JOIN briefready_accounts a
   WHERE p.id=? AND p.owner_id=? AND a.email=? AND a.id<>p.owner_id
   ON CONFLICT DO NOTHING
   """)){s.setObject(1,project);s.setObject(2,owner);s.setString(3,email.strip().toLowerCase(Locale.ROOT));return s.executeUpdate()==1;}
 }
 public boolean revoke(UUID owner,UUID project,UUID reviewer)throws SQLException{
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   DELETE FROM briefready_reviewers r USING briefready_projects p
   WHERE r.project_id=p.id AND p.id=? AND p.owner_id=? AND r.account_id=?
   """)){s.setObject(1,project);s.setObject(2,owner);s.setObject(3,reviewer);return s.executeUpdate()==1;}
 }
 public record Member(UUID id,String email){}
 public List<Member> members(UUID owner,UUID project)throws SQLException{
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   SELECT a.id,a.email FROM briefready_reviewers r JOIN briefready_projects p ON p.id=r.project_id
   JOIN briefready_accounts a ON a.id=r.account_id WHERE p.id=? AND p.owner_id=? ORDER BY a.email LIMIT 100
   """)){s.setObject(1,project);s.setObject(2,owner);try(var r=s.executeQuery()){var out=new ArrayList<Member>();while(r.next())out.add(new Member(r.getObject(1,UUID.class),r.getString(2)));return List.copyOf(out);}}
 }
 public List<Review> inbox(UUID reviewer)throws SQLException{
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   SELECT p.id,p.version,p.name,p.request_text,p.clarification,p.review_state
   FROM briefready_projects p JOIN briefready_reviewers r ON r.project_id=p.id
   WHERE r.account_id=? AND NOT p.archived ORDER BY p.updated_at DESC LIMIT 20
   """)){s.setObject(1,reviewer);try(var r=s.executeQuery()){var out=new ArrayList<Review>();while(r.next())out.add(new Review(r.getObject(1,UUID.class),r.getLong(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6)));return List.copyOf(out);}}
 }
 public boolean decide(UUID reviewer,UUID project,long version,String decision,String comment)throws SQLException{
  if(version<0||!Set.of("APPROVED","REJECTED").contains(Objects.requireNonNullElse(decision,""))||comment==null||comment.length()>2000)throw new IllegalArgumentException();
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   INSERT INTO briefready_approvals(project_id,version,reviewer_id,decision,comment)
   SELECT p.id,p.version,r.account_id,?,? FROM briefready_projects p JOIN briefready_reviewers r ON r.project_id=p.id
   WHERE p.id=? AND p.version=? AND r.account_id=? AND NOT p.archived
   FOR UPDATE OF p,r
   ON CONFLICT DO NOTHING
   """)){s.setString(1,decision);s.setString(2,comment);s.setObject(3,project);s.setLong(4,version);s.setObject(5,reviewer);return s.executeUpdate()==1;}
 }
 public List<Decision> decisions(UUID owner,UUID project)throws SQLException{
  try(var c=ds.getConnection();var s=c.prepareStatement("""
   SELECT d.version,d.reviewer_id,d.decision,d.comment,d.decided_at FROM briefready_approvals d
   JOIN briefready_projects p ON p.id=d.project_id WHERE p.id=? AND p.owner_id=?
   ORDER BY d.version DESC,d.decided_at DESC LIMIT 100
   """)){s.setObject(1,project);s.setObject(2,owner);try(var r=s.executeQuery()){var out=new ArrayList<Decision>();while(r.next())out.add(new Decision(r.getLong(1),r.getObject(2,UUID.class),r.getString(3),r.getString(4),r.getTimestamp(5).toInstant()));return List.copyOf(out);}}
 }
}
