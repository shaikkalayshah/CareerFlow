# Run CareerFlow before cloud deployment

The Docker image packages the React account workspace inside Spring Boot. PostgreSQL stores records and private PDFs. The public Sites demo remains separate. This setup uses fictional records, local coaching and local verification files. No AI key, SMTP credentials or live job provider are required.

## Local setup

Use Docker with the Compose v2 plugin, Python 3.10+ and Java 21. Run these commands from the repository root in PowerShell or a terminal. On Windows, use py instead of python3 if necessary.

```sh
python3 ops/deploy/local-env.py
docker compose --env-file .env.local up --build -d
docker compose --env-file .env.local ps
python3 ops/deploy/run-local.py
```

The first command creates random credentials once. Keep .env.local private and reuse it on subsequent starts. Do not regenerate it for an existing database volume. The two servers serve different purposes.

| Address | Purpose |
|---|---|
| http://127.0.0.1:18081 | Local sign-up, verification and workspace testing. The Python helper extracts the built JAR and runs it on loopback with local mail. |
| http://127.0.0.1:18080 | Staging container. Check /health/ready here. Secure cookies stay on and registration is unavailable without a production mail service. |
| 127.0.0.1:55432 | Local PostgreSQL 16, database careerflow. The application role can create schema objects and has no superuser access. |

Register a fictional address ending in @example.test on port 18081. Open the latest matching message in the .careerflow/mail folder under your home directory. Enter its code in CareerFlow, then delete the message. Sign in and try Career assistant using a fictional application. No private data goes to an external model. To stop, press Ctrl+C in the helper terminal, then run the following command. The named database volume remains available.

```sh
docker compose --env-file .env.local down
```

Do not expose the local ports on a public interface. The Docker build excludes personal environment files, local artifacts and test mail. The container workflow creates its own disposable project and removes only that project's test volume. Run bash ops/deploy/check-stack.sh in an isolated clean checkout with unused ports and no .env.local to reproduce it.

## Future staging on Render and Neon

This section is a plan. The repository does not provision cloud resources or publish containers. Do not connect a production database or use actual candidate data.

1. After hosting approval, choose an isolated free Neon project with an empty development database and a non-superuser role that can run Flyway. Choose the direct connection endpoint. Confirm the free tier and region before proceeding.
2. Use the manual Blueprint at ops/deploy/render.yaml from the repository root. Inspect the plan before applying it. It requests one free Docker service and turns automatic deploys off. No managed Render database is included. A Blueprint creation may start its initial deployment immediately.
3. Set the four private values in the provider dashboard. JDBC_URL has the form jdbc:postgresql://DIRECT_HOST:5432/DATABASE?sslmode=verify-full&sslrootcert=/etc/ssl/certs/ca-certificates.crt with the Neon hostname and database substituted. DB_USER and DB_PASSWORD are separate. CAREERFLOW_MFA_KEY is a fresh base64-encoded 32-byte random key. Store a protected recovery copy separately. Never reuse local credentials or commit these values.
4. Verify TLS and database identity, HTTPS redirects, health checks, migration history, cookie security and restart persistence. Test an isolated rollback. Keep the local profile off. If a check fails, keep access restricted and review the release guide. The test mailbox cannot be enabled by setting a cloud API key.
5. For controlled pilot sign-ups, configure [hosted accounts](hosted-accounts.md). Before production verify provider delivery, independent backups, uptime monitoring and recovery. A sleeping free server can miss reminders. External AI requires a separate privacy review and explicit consent. Keep the public demo independent until release approval.

[Render Blueprint reference](https://render.com/docs/blueprint-spec) · [Neon connection guide](https://neon.com/docs/connect/connect-from-any-app) · [Release gates](release.md)
