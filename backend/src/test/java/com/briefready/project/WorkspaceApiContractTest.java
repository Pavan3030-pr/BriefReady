package com.briefready.project;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.sql.SQLException;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WorkspaceApiContractTest {
    @Test void invalidInputAndDatabaseFailureHaveSafeContracts() throws Exception {
        var accounts=mock(AccountService.class);
        var repository=mock(ProjectRepository.class);
        var owner=java.util.UUID.randomUUID();
        when(accounts.authenticate("token")).thenReturn(owner);
        when(repository.list(owner,false,0,0)).thenThrow(new IllegalArgumentException("private detail"));
        when(repository.list(owner,false,50,0)).thenThrow(new SQLException("private database detail"));
        var mvc=MockMvcBuilders.standaloneSetup(new ProjectController(repository,accounts))
            .setControllerAdvice(new WorkspaceErrors()).build();
        mvc.perform(get("/api/v1/projects").header("Authorization","Bearer token").param("limit","0"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(get("/api/v1/projects").header("Authorization","Bearer token"))
            .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("WORKSPACE_UNAVAILABLE"))
            .andExpect(jsonPath("$.message").value("Workspace temporarily unavailable."));
    }
}
