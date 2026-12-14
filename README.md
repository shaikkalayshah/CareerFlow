# CareerFlow

AI-powered career management platform built with React, Java Spring Boot and PostgreSQL. AI features are planned and disabled in this pilot.

[Open the public demo](https://careerflow-pilot-in.coiledcondor4.chatgpt.site) · [Product introduction](https://careerflow-pilot-in.coiledcondor4.chatgpt.site/#welcome)

**Development pilot • 14 December 2026**
The hosted demo uses fictional records and resets on reload. This package contains the separate React account client and Spring Boot service under development. The demo never connects to this database. Use fictional information only.

## Signed-in application tracker

See the [operations guide](docs/operations.md) for notification preferences, admin access, moderation, monitoring and capacity controls.

See the [career assistant guide](docs/assistant.md) for private rules-based coaching, templates and mock interviews. External AI and automatic transcription remain disabled.

See the [offer and analytics guide](docs/offers.md) for CTC and LPA entry, take-home estimates, weighted comparisons, first-response dates and conversion metrics.

Use the [interview preparation guide](docs/preparation.md) for role tracks, private answer review, graded aptitude tests and progress.

The [job discovery guide](docs/discovery.md) covers matching, saved jobs, reporting and daily alerts. Set JOBICY_ENABLED=true for the public Jobicy remote feed or JOBS_DEMO=true for offline fixtures. Leave both unset to disable refresh.

The [resume guide](docs/resumes.md) covers private PDF uploads, the builder, version history, application linking and estimated keyword alignment.

See the [interview guide](docs/interviews.md) for round scheduling, feedback, in-app reminders, ICS downloads and Google Calendar drafts.

The [tracker guide](docs/pipeline.md) covers the dashboard, weekly goal, 15-stage board, list and table, duplicate handling, CSV transfers and 30-day recovery. See the [REST contract](api/contracts.md#implemented-development-subset) for integration details. The signed-in service runs locally. The public demo continues to use its own fixtures.

## Public demo source

The `demo/` directory contains the standalone React dashboard. From that directory run `npm ci`, `node --test src/model.test.mjs`, then `npm run build`. Run `npm exec vite` to explore locally. The separate `web/` directory is the account client for the Spring Boot service.

## Run locally

Prerequisites are Java 21 JDK, Maven 3.9+, Node 22.12+ with npm and a disposable PostgreSQL database. Use a dedicated local role that owns only this database. Configure JDBC_URL, DB_USER and DB_PASSWORD in your IDE or process environment. Example JDBC URL is jdbc:postgresql://localhost:5432/careerflow. Do not commit credentials.

From the project root on Windows PowerShell run

```powershell
Set-Location web
npm ci
npm run build
Set-Location ../server
New-Item -ItemType Directory -Force src/main/resources/static
Copy-Item -Recurse -Force ../web/dist/* src/main/resources/static/
mvn test
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=local --server.address=127.0.0.1 --server.servlet.session.cookie.secure=false"
```

On Linux or macOS run

```sh
(cd web && npm ci && npm run build)
mkdir -p server/src/main/resources/static
cp -R web/dist/. server/src/main/resources/static/
cd server
mvn test
mvn spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=local --server.address=127.0.0.1 --server.servlet.session.cookie.secure=false"
```

Use http://127.0.0.1:8080 only on loopback for the local HTTP override. Keep secure cookies enabled for HTTPS. Flyway applies migrations on startup. Use a disposable database. Migration V3 puts existing active test users into pending verification. Use **Verify email** and **Resend code** to restore access.

### Local sign-in and recovery

1. Register a fictional address with a unique test password. The server writes a local text message under `%USERPROFILE%\.careerflow\mail` on Windows or `~/.careerflow/mail` on macOS and Linux. Open the newest message matching your address and action, then paste just the code into the form. No email leaves your computer.
2. Verification codes last 24 hours. After verification, sign in and choose your target role, skills and goal. Add an application and view its timeline. Try deleting it and restoring it from the recycle bin.
3. Use **Sessions** to sign out another session. Sessions expire after seven days at most. The session registry tracks revocation and expiry. The servlet container keeps authentication state in memory, so restarting the server ends access and can leave stale entries until expiry.
4. Use **Forgot password?** with your verified address. A reset code lasts 15 minutes. Completing a reset revokes all existing logins. Requests for another code are limited to once per minute per account and purpose.
5. Delete the local test messages after use. They contain plaintext one-time codes. Never serve, share or commit this folder. The local mailbox requires the local profile and explicit loopback binding. Without a mailbox, registration and code delivery return 503.

Run `mvn package` after copying the frontend to build the executable jar.

## Account security

[Manage your profile, onboarding, themes, browser alerts and personal data](docs/profile-and-privacy.md). The signed-in client supports optional remembered sessions, downloadable account data and confirmed account deletion. Run `npm test` in `web/` for the component suite.

[Set up authenticator codes, recovery codes and linked Google, GitHub or LinkedIn sign-in](docs/sign-in.md). Provider credentials and the authenticator encryption key are optional for local password-only development. Real provider sign-in has not been tested.

## Evidence and boundaries

The public React build passed five Node model tests. A Chrome check added a role and verified the total and first row. The account React build compiled. The original four Spring MockMvc test methods passed on an isolated PostgreSQL 16.4 database with Java 21, including CSRF rejection, validation, login, duplicate registration, profile changes, application ownership, duplicate warning, stale edit, history, deletion and restore. The local test runtime used explicit Java 21 source and target compiler settings and the Mockito Java agent. H2 is the default test adapter. After correcting Mockito initialization, all four tests also passed on H2. Use TEST_JDBC and TEST_USER only for a fresh disposable test database with isolated local authentication. Never target a live database.

The private client has not had an end-to-end browser test. No public account service is deployed. BCrypt, CSRF, principal-scoped JDBC queries, secure cookie defaults and an idle timeout are present. Development accounts require verification. Production email delivery, live provider validation, authenticator browser testing, shared session storage, distributed throttling, admin authorization, purge jobs and row policies remain release blockers.

The hosted dashboard uses a fictional fixture of 48 applications. Its visual sparklines are illustrative. The sample charts and totals use browser dates. It offers a single scheduled round per record, local keyword matching, practice prompts, sample listings, offer records and offline templates. Production feed monitoring, real AI, voice, notification delivery, full automation, PWA, admin, backups, production hosting and full QA remain incomplete. No uptime, free capacity, compliance or security guarantee is made.

## Approved pilot architecture

1. Prefer React, TypeScript and Spring Boot with PostgreSQL. Use Sites for the public experience and interactive fictional demo. Serve the signed-in React build and API together on a Java host for first-party cookies. Alternative — use a Sites Worker with D1 and R2 for the application, trading away the Java backend and PostgreSQL-specific controls. A second option is a Sites gateway to a Java origin, subject to cookie and origin validation.
2. Use a ₹0 pilot with bounded shared capacity. Keep production release gated on recovery, security, delivery and performance evidence. No automatic plan upgrades. If all targets apply from first public use, keep the site demo-only until sufficient free infrastructure is verified.
3. Keep private AI processing disabled until a suitable provider and retention terms are approved. Use local keyword analysis and templates meanwhile. Obtain separate opt-in for reminders, review each recruiter communication and show an exact data preview before AI sharing.

## Review order

- [Architecture, provider evidence and operating model](docs/architecture.md)
- [ER diagram](docs/relationships.pdf) and [data dictionary](docs/dictionary.md)
- [HTTP contracts](api/contracts.md)
- [Environment and recovery](ops/operations.md)
- [Delivery and acceptance](tests/acceptance.md)

## Repository map

`demo/src/` contains the fictional workspace and its model tests. `web/src/account.jsx` is the signed-in client. `server/src/main/java/dev/careerflow/` contains the Spring Boot service and controllers. Flyway migrations are in `server/src/main/resources/db/migration/`. The verification workflow in `.github/workflows/verify.yml` builds both clients and runs demo and Java tests. See `tests/acceptance.md` for pending release checks.

## Planned small acceptance fixture

An isolated recruiter session opens as fictional graduate Mira Rao in Hyderabad, targeting Java backend roles with a weekly goal of four. Cedar Kite Labs has an interview for Backend Associate, two rounds and one linked resume. Fern Circuit has offered a Graduate Engineer position after an interview. Blue Orchard has rejected an application. North Prism is saved. All names and records are illustrative. Reset destroys only this session's sandbox. Disable external calls, uploads and outbound messages in shared demonstrations. A registered user's optional sample set uses a removable batch ID and is excluded from personal analytics by default.
