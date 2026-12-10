package com.briefready.project;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary. Owner IDs must come from authenticated server context, never request bodies. */
public final class ProjectRepository {
    private final DataSource dataSource;
    public ProjectRepository(DataSource dataSource) { this.dataSource = java.util.Objects.requireNonNull(dataSource); }

    public record Project(UUID id, String name, String request, String clarification,
                          boolean archived, long version, Instant updatedAt, String reviewState) {}

    public Project create(UUID owner, String name) throws SQLException {
        return create(owner,name,"","","");
    }
    public Project create(UUID owner,String name,String request,String clarification,String reviewState) throws SQLException {
        validateName(name);
        if(request==null||request.length()>12000||clarification==null||clarification.length()>6000||reviewState==null||reviewState.length()>500000) throw new IllegalArgumentException("Invalid project draft");
        UUID id = UUID.randomUUID();
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement("""
                 INSERT INTO briefready_projects (id, owner_id, name, request_text, clarification, review_state)
                 SELECT ?, a.id, ?, ?, ?, ? FROM briefready_accounts a WHERE a.id=? FOR KEY SHARE OF a RETURNING id,name,request_text,clarification,archived,version,updated_at,review_state
                 """)) {
            s.setObject(1,id); s.setString(2,name.strip()); s.setString(3,request); s.setString(4,clarification); s.setString(5,reviewState); s.setObject(6,owner);
            try (ResultSet r = s.executeQuery()) { if (!r.next()) throw new SQLException("Project creation failed"); return read(r); }
        }
    }

    public Optional<Project> find(UUID owner, UUID id) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement("""
                 SELECT id,name,request_text,clarification,archived,version,updated_at,review_state
                 FROM briefready_projects WHERE owner_id=? AND id=?
                 """)) {
            s.setObject(1,owner); s.setObject(2,id);
            try (ResultSet r = s.executeQuery()) { return r.next()?Optional.of(read(r)):Optional.empty(); }
        }
    }

    public List<Project> list(UUID owner, boolean archived, int limit, int offset) throws SQLException {
        if (limit < 1 || limit > 100 || offset < 0 || offset > 100000) throw new IllegalArgumentException("Invalid page");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement("""
                 SELECT id,name,request_text,clarification,archived,version,updated_at,review_state
                 FROM briefready_projects WHERE owner_id=? AND archived=?
                 ORDER BY updated_at DESC,id LIMIT ? OFFSET ?
                 """)) {
            s.setObject(1,owner); s.setBoolean(2,archived); s.setInt(3,limit); s.setInt(4,offset);
            try (ResultSet r = s.executeQuery()) {
                List<Project> result = new ArrayList<>();
                while (r.next()) result.add(read(r));
                return List.copyOf(result);
            }
        }
    }

    /** Empty result means absent, unauthorized or stale revision; callers must not distinguish ownership. */
    public Optional<Project> update(UUID owner, UUID id, long expectedVersion, String name,
                                    String request, String clarification, boolean archived, String reviewState) throws SQLException {
        validateName(name);
        if (reviewState == null || reviewState.length() > 500000 || expectedVersion < 0 || request == null || request.length() > 12000 ||
            clarification == null || clarification.length() > 6000) throw new IllegalArgumentException("Invalid project draft");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement("""
                 UPDATE briefready_projects SET name=?,request_text=?,clarification=?,archived=?,review_state=?,
                 version=version+1,updated_at=CURRENT_TIMESTAMP
                 WHERE owner_id=? AND id=? AND version=?
                 RETURNING id,name,request_text,clarification,archived,version,updated_at,review_state
                 """)) {
            s.setString(1,name.strip()); s.setString(2,request); s.setString(3,clarification);
            s.setBoolean(4,archived); s.setString(5,reviewState); s.setObject(6,owner); s.setObject(7,id); s.setLong(8,expectedVersion);
            try (ResultSet r = s.executeQuery()) { return r.next()?Optional.of(read(r)):Optional.empty(); }
        }
    }

    public List<Project> history(UUID owner, UUID id, int limit, int offset) throws SQLException {
        if(limit<1 || limit>50 || offset<0 || offset>100000) throw new IllegalArgumentException("Invalid page");
        try(var c=dataSource.getConnection();var s=c.prepareStatement("""
            SELECT v.project_id AS id,v.name,v.request_text,v.clarification,v.archived,v.version,v.updated_at,v.review_state
            FROM briefready_project_versions v JOIN briefready_projects p ON p.id=v.project_id
            WHERE p.owner_id=? AND p.id=? ORDER BY v.version DESC LIMIT ? OFFSET ?
            """)){
            s.setObject(1,owner);s.setObject(2,id);s.setInt(3,limit);s.setInt(4,offset);
            try(var r=s.executeQuery()){var result=new ArrayList<Project>();while(r.next())result.add(read(r));return List.copyOf(result);}
        }
    }

    public boolean delete(UUID owner, UUID id, long expectedVersion) throws SQLException {
        if(expectedVersion<0) throw new IllegalArgumentException("Invalid revision");
        try (Connection c = dataSource.getConnection();
             PreparedStatement s = c.prepareStatement("DELETE FROM briefready_projects WHERE owner_id=? AND id=? AND version=?")) {
            s.setObject(1,owner); s.setObject(2,id); s.setLong(3,expectedVersion);
            return s.executeUpdate()==1;
        }
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 120) throw new IllegalArgumentException("Invalid project name");
    }

    private static Project read(ResultSet r) throws SQLException {
        return new Project(r.getObject("id",UUID.class),r.getString("name"),r.getString("request_text"),
                r.getString("clarification"),r.getBoolean("archived"),r.getLong("version"),
                r.getTimestamp("updated_at").toInstant(),r.getString("review_state"));
    }
}
