package com.briefready.project;
import javax.sql.DataSource;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.*;
import java.sql.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

public final class AccountService {
 private final DataSource ds;
 private final SecureRandom random=new SecureRandom();
 public AccountService(DataSource ds){this.ds=ds;}
 private byte[] random(int n){byte[] b=new byte[n];random.nextBytes(b);return b;}
 private static byte[] hash(String password,byte[] salt){
  var spec=new PBEKeySpec(password.toCharArray(),salt,600000,256);
  try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
  catch(GeneralSecurityException e){throw new IllegalStateException(e);}finally{spec.clearPassword();}
 }
 private static byte[] digest(String token){try{return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
 private static String email(String value){if(value==null||value.length()>254||!value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))throw new IllegalArgumentException();return value.toLowerCase(Locale.ROOT);}
 private static void password(String p){if(p==null||p.length()<12||p.length()>128)throw new IllegalArgumentException();}
 public void register(String address,String p)throws SQLException{
  String e=email(address);password(p);byte[] salt=random(16);
  try(var c=ds.getConnection();var s=c.prepareStatement("INSERT INTO briefready_accounts(id,email,salt,password_hash) VALUES (?,?,?,?) ON CONFLICT(email) DO NOTHING")){
   s.setObject(1,UUID.randomUUID());s.setString(2,e);s.setBytes(3,salt);s.setBytes(4,hash(p,salt));s.executeUpdate();
  }
 }
 public String login(String address,String p)throws SQLException{
  String e=email(address);password(p);
  try(var c=ds.getConnection()){
   c.setAutoCommit(false);
   UUID id=null;byte[] salt=new byte[16],expected=new byte[32];boolean allowed=false;
   try(var s=c.prepareStatement("SELECT id,salt,password_hash,(locked_until IS NULL OR locked_until < now()) AS allowed FROM briefready_accounts WHERE email=? FOR UPDATE")){
    s.setString(1,e);try(var r=s.executeQuery()){if(r.next()){id=r.getObject(1,UUID.class);salt=r.getBytes(2);expected=r.getBytes(3);allowed=r.getBoolean(4);}}
   }
   boolean valid=MessageDigest.isEqual(hash(p,salt),expected)&&id!=null&&allowed;
   if(!valid){if(id!=null&&allowed)try(var s=c.prepareStatement("UPDATE briefready_accounts SET failures=failures+1,locked_until=CASE WHEN failures>=4 THEN now()+interval '15 minutes' ELSE NULL END WHERE id=?")){s.setObject(1,id);s.executeUpdate();}c.commit();throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);}
   try(var s=c.prepareStatement("UPDATE briefready_accounts SET failures=0,locked_until=NULL WHERE id=?")){s.setObject(1,id);s.executeUpdate();}
   String token=Base64.getUrlEncoder().withoutPadding().encodeToString(random(32));
   try(var s=c.prepareStatement("DELETE FROM briefready_sessions WHERE account_id=? OR expires_at<=now()")){s.setObject(1,id);s.executeUpdate();}
   try(var s=c.prepareStatement("INSERT INTO briefready_sessions(token_hash,account_id,expires_at) VALUES (?,?,now()+interval '8 hours')")){s.setBytes(1,digest(token));s.setObject(2,id);s.executeUpdate();}
   c.commit();return token;
  }
 }
 public UUID authenticate(String token)throws SQLException{
  if(token==null||!token.matches("[A-Za-z0-9_-]{43}"))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  try(var c=ds.getConnection();var s=c.prepareStatement("SELECT account_id FROM briefready_sessions WHERE token_hash=? AND expires_at>now()")){
   s.setBytes(1,digest(token));try(var r=s.executeQuery()){if(r.next())return r.getObject(1,UUID.class);}
  }throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
 }
 public void changePassword(String token,String current,String replacement)throws SQLException{
  password(current);password(replacement);
  if(current.equals(replacement))throw new IllegalArgumentException();
  UUID id=authenticate(token);
  try(var c=ds.getConnection()){
   c.setAutoCommit(false);
   try{
    try(var q=c.prepareStatement("SELECT a.salt,a.password_hash FROM briefready_accounts a JOIN briefready_sessions s ON s.account_id=a.id WHERE a.id=? AND s.token_hash=? AND s.expires_at>now() FOR UPDATE OF a")){
     q.setObject(1,id);q.setBytes(2,digest(token));
     try(var r=q.executeQuery()){if(!r.next()||!MessageDigest.isEqual(hash(current,r.getBytes(1)),r.getBytes(2)))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);}
    }
    byte[] salt=random(16);
    try(var q=c.prepareStatement("UPDATE briefready_accounts SET salt=?,password_hash=?,failures=0,locked_until=NULL WHERE id=?")){
     q.setBytes(1,salt);q.setBytes(2,hash(replacement,salt));q.setObject(3,id);q.executeUpdate();
    }
    try(var q=c.prepareStatement("DELETE FROM briefready_sessions WHERE account_id=?")){q.setObject(1,id);q.executeUpdate();}
    c.commit();
   }catch(SQLException|RuntimeException e){c.rollback();throw e;}
  }
 }
 public void deleteAccount(String token,String current)throws SQLException{
  password(current);UUID id=authenticate(token);
  try(var c=ds.getConnection()){
   c.setAutoCommit(false);
   try{
    try(var q=c.prepareStatement("SELECT salt,password_hash FROM briefready_accounts WHERE id=? FOR UPDATE")){
     q.setObject(1,id);try(var r=q.executeQuery()){if(!r.next()||!MessageDigest.isEqual(hash(current,r.getBytes(1)),r.getBytes(2)))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);}
    }
    try(var q=c.prepareStatement("SELECT 1 FROM briefready_sessions WHERE account_id=? AND token_hash=? AND expires_at>now() FOR UPDATE")){
     q.setObject(1,id);q.setBytes(2,digest(token));try(var r=q.executeQuery()){if(!r.next())throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);}
    }
    for(String sql:List.of("DELETE FROM briefready_projects WHERE owner_id=?","DELETE FROM briefready_approvals WHERE reviewer_id=?","DELETE FROM briefready_accounts WHERE id=?")){
     try(var q=c.prepareStatement(sql)){q.setObject(1,id);q.executeUpdate();}
    }
    c.commit();
   }catch(SQLException|RuntimeException e){c.rollback();throw e;}
  }
 }
 public void logout(String token)throws SQLException{
  if(token==null||token.length()!=43)return;
  try(var c=ds.getConnection();var s=c.prepareStatement("DELETE FROM briefready_sessions WHERE token_hash=?")){s.setBytes(1,digest(token));s.executeUpdate();}
 }
}
