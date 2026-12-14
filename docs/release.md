# Release checklist and recovery runbook

**Release decision — fictional demo only.** The public Sites build and the signed-in Spring Boot application run independently. Do not put real candidate records into either pilot. A passing workflow authorizes further evaluation only. Production registration, private AI, live email and automatic deployment remain disabled.

## Reproduce the checks

Use the README's setup instructions on a clean checkout. The Verify workflow builds demo and web separately, packages the account client into Spring Boot, and runs the Java tests with H2. The browser and recovery steps use an ephemeral PostgreSQL 16 service with fictional data. Look for RELEASE lines in the workflow log. The workspace-previews artifact contains synthetic screenshots for seven days.

- Chromium runs the full scripted path, including synthetic audio. Firefox and WebKit cover account creation, verification, onboarding, a keyboard-accessible status change and notifications at multiple widths. These engines do not establish physical device or screen reader compatibility.
- The load smoke test uses 100 simultaneous authenticated reads on one fictional account for each path. It measures client elapsed time on the runner. It does not demonstrate 100 distinct users, write throughput or production latency. Investigate warnings before release.
- The static offline sheet is the only Cache Storage entry the application creates. Open Offline practice to rehearse without an account. After one online load, an offline visit to the root serves the practice sheet. Private API requests require connectivity. Test installation separately using the browser's install or Add to Home Screen command.
- Inspect the dependency scan summary for actual coverage, database freshness and findings. A failed or missing scanner is an unknown result. Review all findings and block critical ones. Keep demo-only credentials, private test logs and personal records out of artifacts.

## Candidate deployment and rollback

Build from a reviewed commit in a clean directory with Java 21, Node 24 and Maven. Copy web/dist into server/src/main/resources/static before Maven verify. Keep the resulting JAR, its SHA-256 hash and the commit ID together in private release storage. The CI staging smoke script accepts a disposable loopback database named cf_stage_* and uses port 18081. Set JDBC_URL, DB_USER and DB_PASSWORD for that database. Run bash ops/deploy/verify-local.sh server/target/careerflow-0.1.0.jar. It starts the candidate, checks the database, private route denial and UI, then stops the process.

For a future host use a dedicated HTTPS origin, set APP_ORIGIN to that exact origin, inject secrets at runtime and restrict database access to the service. Keep secure cookies enabled. Use separate databases, MFA keys and provider credentials for each environment. Never expose the local mailbox or the development profile. Set the DNS record and certificate at the approved host before configuring OAuth redirects. Check /health/live and /health/ready independently. Use an external probe for missed jobs and downtime.

Keep the previous artifact available. Freeze writes before migration, take a verified backup and rehearse upgrading a restored copy. Use backward-compatible migrations. If readiness, login, ownership or error budgets regress, stop traffic and return to the previous compatible artifact. Re-run probes and restore traffic gradually. If schemas are incompatible, keep traffic off and reconcile writes before any database cutover. No automatic destructive rollback is configured.

## Backups

PostgreSQL contains the private PDF bytes. The backup scripts require Bash, GnuPG, PostgreSQL client tools compatible with the server and a private backup directory on a filesystem supporting hard links. Use a dedicated account, protected pgpass file and a long random passphrase in a mode-0600 BACKUP_KEY_FILE stored separately from archives. Keep a separate protected copy of the MFA encryption key.

1. Set PGHOST, PGPORT, PGUSER, PGDATABASE, BACKUP_DIR and BACKUP_KEY_FILE. Run bash ops/backup/snapshot.sh. It creates an encrypted custom-format dump, validates the stream and prunes matching local archives over 30 days old. Never put snapshots or keys in the repository.
2. Adapt ops/deploy/daily.cron.example for a trusted always-on worker. Configure independent encrypted off-site storage and lifecycle rules. Alert the operator on a failed job, missing remote verification or a checkpoint older than 24 hours. The example does not install a scheduler or provide a remote destination.
3. Restore trusted archives only on an isolated server with outbound delivery blocked. Set PGDATABASE to a new cf_restore_* name. Run bash ops/backup/restore.sh followed by the encrypted filename. The script verifies integrity and creates a fresh database. It invalidates sessions, verification tokens and remembered devices, suppresses queued previews and turns off preview consent.
4. Compare counts, migrations and PDF hashes. Review administrative grants, apply post-snapshot deletions, reset credentials as appropriate, rotate affected secrets and test data isolation before reconnecting anything. Never serve a restored copy until deletion reconciliation is available. Time quarterly drills against the four-hour target.

## Production evidence still required

[Render Free](https://render.com/docs/free) can sleep after 15 idle minutes and its free PostgreSQL databases expire after 30 days without backups. [Neon Free](https://neon.com/docs/introduction/plans) offers up to six hours of restore history within a change allowance. Neither establishes the requested month of backups. No provider has been provisioned. Review capacity and permissions before any deployment.

Require independent evidence for email delivery and provider consent, day-long alert coverage, restore with deletion reconciliation, production rollback, critical incident routing, separate-user load, mobile Safari and Android devices, Edge, keyboard and screen reader accessibility, field Core Web Vitals and monthly uptime. Keep private AI off pending provider review. No billing upgrade is authorized.
