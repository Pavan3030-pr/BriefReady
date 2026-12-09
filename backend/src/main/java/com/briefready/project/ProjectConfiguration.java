package com.briefready.project;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.postgresql.ds.PGSimpleDataSource;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

@Configuration
@ConditionalOnProperty(name="briefready.projects.enabled",havingValue="true")
public class ProjectConfiguration {
    @Bean
    HikariDataSource projectDataSource(@Value("${briefready.projects.jdbc-url}") String url,
                                        @Value("${briefready.projects.username}") String username,
                                        @Value("${briefready.projects.password}") String password) throws Exception {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(url); ds.setUser(username); ds.setPassword(password);
        ds.setConnectTimeout(20); ds.setSocketTimeout(30); ds.setLoginTimeout(25);
        ds.setCurrentSchema("briefready");
        ProjectMigrations.apply(ds);
        HikariConfig config=new HikariConfig();
        config.setDataSource(ds); config.setMaximumPoolSize(4); config.setMinimumIdle(0);
        config.setConnectionTimeout(25000); config.setIdleTimeout(60000); config.setMaxLifetime(600000);
        config.setPoolName("briefready-projects");
        return new HikariDataSource(config);
    }
    @Bean ProjectRepository projectRepository(HikariDataSource ds){return new ProjectRepository(ds);}
    @Bean CollaborationRepository collaborationRepository(HikariDataSource ds){return new CollaborationRepository(ds);}
    @Bean AccountService accountService(HikariDataSource ds){return new AccountService(ds);}
}
