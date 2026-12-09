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
    private final AccountService accounts;
    public ProjectController(ProjectRepository repository,AccountService accounts){this.repository=repository;this.accounts=accounts;}
    public record Create(String name,String request,String clarification,String reviewState) {}
    public record Update(String name,String request,String clarification,boolean archived,long version,String reviewState) {}
    @GetMapping
    public List<ProjectRepository.Project> list(@RequestHeader(value="Authorization",required=false) String key,
        @RequestParam(defaultValue="false") boolean archived,@RequestParam(defaultValue="50") int limit,
        @RequestParam(defaultValue="0") int offset) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null); return repository.list(owner,archived,limit,offset);
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectRepository.Project create(@RequestHeader(value="Authorization",required=false) String key,@RequestBody Create body) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null); return repository.create(owner,body.name(),body.request()==null?"":body.request(),body.clarification()==null?"":body.clarification(),body.reviewState()==null?"":body.reviewState());
    }
    @GetMapping("/{id}")
    public ProjectRepository.Project get(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null); return repository.find(owner,id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @PutMapping("/{id}")
    public ProjectRepository.Project update(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,@RequestBody Update body) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null); return repository.update(owner,id,body.version(),body.name(),body.request(),body.clarification(),body.archived(),body.reviewState()==null?"":body.reviewState())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Project unavailable or changed"));
    }
    @GetMapping("/{id}/history")
    public List<ProjectRepository.Project> history(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,
        @RequestParam(defaultValue="10") int limit,@RequestParam(defaultValue="0") int offset) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null);
        return repository.history(owner,id,limit,offset);
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader(value="Authorization",required=false) String key,@PathVariable UUID id,@RequestParam long version) throws SQLException {
        UUID owner=accounts.authenticate(key!=null&&key.startsWith("Bearer ")?key.substring(7):null); if(!repository.delete(owner,id,version)) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void invalid() {}
}
