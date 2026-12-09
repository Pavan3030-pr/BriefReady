# Workspace database recovery

Production uses the briefready schema. A schema is not a credential boundary.

## Backup and restore rehearsal (operator)

Use PostgreSQL client tools compatible with the server version. Supply connection credentials through protected environment variables or a restricted password file; never commit them. Use a separate, disposable restore database, never the shared production database.

```sh
pg_dump --format=custom --schema=briefready --no-owner --no-acl --file=briefready.dump "$SOURCE_DATABASE_URL"
pg_restore --list briefready.dump
pg_restore --exit-on-error --single-transaction --no-owner --no-acl --dbname="$RESTORE_DATABASE_URL" briefready.dump
psql "$RESTORE_DATABASE_URL" -v ON_ERROR_STOP=1 -c 'SELECT version FROM briefready.briefready_schema_history ORDER BY version'
```

Compare source and restored table counts during a quiescent backup window, verify project history, reviewer membership and approval records, and exercise authenticated CRUD against the isolated restore. Encrypt backups, restrict access and set retention. Do not restore into an existing schema without an approved recovery plan. Record restore duration and backup timestamp. A documented procedure is not evidence of a completed rehearsal.

## Credential isolation

Provision a dedicated login and schema owner with an administrator. Grant only the necessary database connection and schema access; verify inherited PUBLIC privileges and cross-schema access before using the role. Rotate the application secret through the hosting provider. Do not revoke shared roles or modify other applications without their owners' approval.

The existing shared free database requires operator action for credential isolation and expiry management. No production backup or restore is claimed here.
