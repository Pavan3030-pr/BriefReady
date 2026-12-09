package com.briefready.project;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceAuthorizationTest {
    @Test void extractsOnlyBearerCredentials() {
        assertEquals("token",WorkspaceAuthorization.token("Bearer token"));
        assertNull(WorkspaceAuthorization.token(null));
        assertNull(WorkspaceAuthorization.token("Basic token"));
        assertNull(WorkspaceAuthorization.token("Bearer"));
    }
    @Test void errorsDoNotExposeInternalDetails() {
        var errors=new WorkspaceErrors();
        assertEquals(400,errors.invalid().getStatusCode().value());
        assertEquals("INVALID_INPUT",errors.invalid().getBody().get("code"));
        assertEquals(503,errors.unavailable().getStatusCode().value());
        assertEquals("WORKSPACE_UNAVAILABLE",errors.unavailable().getBody().get("code"));
    }
}
