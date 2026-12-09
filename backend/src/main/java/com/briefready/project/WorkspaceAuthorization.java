package com.briefready.project;

/** Shared extraction boundary; account service remains responsible for token verification. */
final class WorkspaceAuthorization {
    private WorkspaceAuthorization() {}
    static String token(String header) {
        return header!=null && header.startsWith("Bearer ") ? header.substring(7) : null;
    }
}
