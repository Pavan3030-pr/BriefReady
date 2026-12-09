package com.briefready.project;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import java.util.UUID;
import java.util.List;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Single-owner opt-in workspace; multi-user authentication is a separate milestone. */
@RestController
@RequestMapping("/api/v1/projects")
@ConditionalOnProperty(name="briefready.projects.enabled",havingValue="true")
public class ProjectController {
    private final ProjectRepository repository;
    private final byte[] secret;
    private final UUID owner;
    public ProjectController(ProjectRepository repository,
            @Value("${briefready.projects.access-key}") String key,
            @Value("${briefready.projects.owner-id}") UUID owner) {
        if (key.length()<32) throw new IllegalArgumentException("Project access key must contain at least 32 characters");
        this.repository=repository; this.secret=key.getBytes(StandardCharsets.UTF_8); this.owner=owner;
    }
    private void authorize(String header) {
        if (header==null || !MessageDigest.isEqual(secret,header.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    public record Create(String name) {}
    public record Update(String name,String request,String clarification,boolean archived,long version,String reviewState) {}
    @GetMapping
    public List<ProjectRepository.Project> list(@RequestHeader(value="X-Workspace-Key",required=false) String key,
        @RequestParam(defaultValue="false") boolean archived,@RequestParam(defaultValue="50") int limit,
        @RequestParam(defaultValue="0") int offset) throws SQLException {
        authorize(key); return repository.list(owner,archived,limit,offset);
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectRepository.Project create(@RequestHeader(value="X-Workspace-Key",required=false) String key,@RequestBody Create body) throws SQLException {
        authorize(key); return repository.create(owner,body.name());
    }
    @GetMapping("/{id}")
    public ProjectRepository.Project get(@RequestHeader(value="X-Workspace-Key",required=false) String key,@PathVariable UUID id) throws SQLException {
        authorize(key); return repository.find(owner,id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @PutMapping("/{id}")
    public ProjectRepository.Project update(@RequestHeader(value="X-Workspace-Key",required=false) String key,@PathVariable UUID id,@RequestBody Update body) throws SQLException {
        authorize(key); return repository.update(owner,id,body.version(),body.name(),body.request(),body.clarification(),body.archived(),body.reviewState()==null?"":body.reviewState())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Project unavailable or changed"));
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader(value="X-Workspace-Key",required=false) String key,@PathVariable UUID id,@RequestParam long version) throws SQLException {
        authorize(key); if(!repository.delete(owner,id,version)) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void invalid() {}
}
