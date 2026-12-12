# Environments and restoration plan

Separate local, test, demo and production origins, credentials, databases and buckets. Use local PostgreSQL, fake mail and synthetic fixtures for development. Production must reject fixture mode. Provide only public URLs to Vite. Inject secrets at runtime from the host secret store.

| Group | Proposed variables |
|---|---|
| Public | VITE_APP_ORIGIN, VITE_SUPPORT_URL |
| Service | SPRING_PROFILES_ACTIVE, APP_ORIGIN, PORT, JDBC_URL, DB_USER, DB_PASSWORD, MIGRATION_USER, MIGRATION_PASSWORD |
| Identity | TOKEN_PEPPER, CAREERFLOW_MFA_KEY, GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET, LINKEDIN_CLIENT_ID, LINKEDIN_CLIENT_SECRET, CALENDAR_REDIRECT_URI |
| Storage | STORAGE_ENDPOINT, PRIVATE_BUCKET, STORAGE_KEY, BACKUP_TARGET, BACKUP_PUBLIC_KEY |
| Integrations | MAIL_API_KEY, MAIL_FROM, JOB_APP_ID, JOB_API_KEY, AI_ENABLED=false, AI_API_KEY, SCHEDULER_SECRET, ALERT_ENDPOINT |
| Defaults | DEFAULT_ZONE=Asia/Kolkata, DEFAULT_CURRENCY=INR, DEFAULT_LOCALE=en-IN |

Disable unconfigured integrations and show their status. Keep decryption keys separate from backup access. Build immutable artifacts from reviewed commits. Apply additive migrations before rolling deployment, smoke test readiness, authentication and profile retrieval, roll back the artifact on failure. Defer destructive changes until rollback window closes.

Daily backup plan requires an independent scheduler, encrypted off-site capacity, retention lifecycle and owner alert destination. Capture a consistent PostgreSQL snapshot and a manifest of immutable private object versions. Copy referenced files, verify hashes, encrypt before transfer, verify remote manifest and retain 30 days. Alert on failed or missing daily checkpoint. For restoration isolate writes, restore a verified snapshot and objects into a clean environment, apply deletion ledger, invalidate sessions, suppress pending external sends, verify tenant isolation and compare counts and hashes before cutover. Roll back DNS or routing if probes fail. Time quarterly drills against four hours. No successful drill or storage allocation is assumed.
