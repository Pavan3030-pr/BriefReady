# Quality gates

Application release candidates must pass the CI release-gate job, the separate security workflow and the PostgreSQL persistence workflow at the same commit SHA. Browser mocks verify interaction contracts, not live persistence. Production acceptance is a separate deployment gate. Do not infer production readiness from a green application build alone.

M31 deferred: email verification, password recovery and independent security assessment. These remain open release risks.
