# Persistent project workspace

Project persistence is disabled by default. Enable only on an HTTPS deployment with a private PostgreSQL database.

Configure server-side environment variables:
- BRIEFREADY_PROJECTS_ENABLED=true
- BRIEFREADY_PROJECTS_JDBC_URL=jdbc:postgresql://HOST:5432/DATABASE
- BRIEFREADY_PROJECTS_USERNAME
- BRIEFREADY_PROJECTS_PASSWORD
- BRIEFREADY_PROJECTS_OWNER_ID (stable UUID)
- BRIEFREADY_PROJECTS_ACCESS_KEY (random secret of at least 32 characters)

Never commit credentials. This is a single-owner workspace, not multi-user authentication. Keep the key private. The browser retains it in component memory only. Autosave is opt-in. Saved reviews are treated as reviewer-edited on reopening. Pending unvalidated links are not automatically reapplied.

Acceptance: run Project persistence CI, then connect on the deployed HTTPS site, create a synthetic project, generate a review, save, reopen, enable autosave, edit, reopen again, archive, restore and delete. Confirm an invalid key cannot list projects. Confirm anonymous review still works. Do not use real client data for acceptance.

The current implementation uses an idempotent startup schema script. Back up the database before schema changes. Search and sort are page-local. Production provisioning and browser acceptance are required before claiming release readiness.
