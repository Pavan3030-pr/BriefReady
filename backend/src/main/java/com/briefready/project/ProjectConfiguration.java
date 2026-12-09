package com.briefready.project;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.postgresql.ds.PGSimpleDataSource;
import java.sql.SQLException;

@Configuration
@ConditionalOnProperty(name="briefready.projects.enabled",havingValue="true")
public class ProjectConfiguration {
    @Bean
    PGSimpleDataSource projectDataSource(@Value("${briefready.projects.jdbc-url}") String url,
                                        @Value("${briefready.projects.username}") String username,
                                        @Value("${briefready.projects.password}") String password) throws Exception {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(url); ds.setUser(username); ds.setPassword(password);
        ds.setConnectTimeout(20); ds.setSocketTimeout(30); ds.setLoginTimeout(25);
        ds.setCurrentSchema("briefready");
        try (var input = getClass().getResourceAsStream("/db/migration/V1__projects.sql")) {
            if (input == null) throw new IllegalStateException("Project schema missing");
            String sql = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            try (var c = ds.getConnection()) {
                c.setAutoCommit(false);
                try (var s = c.createStatement()) { s.execute("CREATE SCHEMA IF NOT EXISTS briefready"); s.execute("SET LOCAL search_path TO briefready"); s.execute(sql); c.commit(); }
                catch (SQLException e) { c.rollback(); throw e; }
            }
        }
        return ds;
    }
    @Bean ProjectRepository projectRepository(PGSimpleDataSource ds){return new ProjectRepository(ds);}
    @Bean CollaborationRepository collaborationRepository(PGSimpleDataSource ds){return new CollaborationRepository(ds);}
    @Bean AccountService accountService(PGSimpleDataSource ds){return new AccountService(ds);}
}
