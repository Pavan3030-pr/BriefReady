package com.briefready.project;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;

/** Transactional, serialized schema upgrades for fresh and existing installations. */
final class ProjectMigrations {
    private ProjectMigrations() {}
    static void apply(DataSource ds) throws Exception {
        try(var c=ds.getConnection()) {
            c.setAutoCommit(false);
            try(var s=c.createStatement()) {
                s.execute("SELECT pg_advisory_xact_lock(184726531, 29)");
                s.execute("CREATE SCHEMA IF NOT EXISTS briefready");
                s.execute("SET LOCAL search_path TO briefready");
                s.execute("CREATE TABLE IF NOT EXISTS briefready_schema_history (version INTEGER PRIMARY KEY, applied_at TIMESTAMPTZ NOT NULL DEFAULT now())");
                boolean applied;
                try(var r=s.executeQuery("SELECT 1 FROM briefready_schema_history WHERE version=1")) { applied=r.next(); }
                if(!applied) {
                    try(var input=ProjectMigrations.class.getResourceAsStream("/db/migration/V1__projects.sql")) {
                        if(input==null)throw new IllegalStateException("Project schema missing");
                        s.execute(new String(input.readAllBytes(),StandardCharsets.UTF_8));
                    }
                    s.execute("INSERT INTO briefready_schema_history(version) VALUES (1)");
                }
                c.commit();
            } catch(Exception e) {
                try { c.rollback(); } catch(SQLException rollback) { e.addSuppressed(rollback); }
                throw e;
            }
        }
    }
}
