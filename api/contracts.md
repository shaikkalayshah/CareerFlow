# REST v1 proposal

Base /api/v1. JSON camelCase, UUID identifiers, ISO dates and offsets, decimal money with ISO currency. Use dictionary business fields mapped to camelCase. Server sets ownership, computed values, states of verification and audit fields. Reject unknown keys. All endpoints require a verified session except registration, verification, recovery, login, challenges, OAuth, public content and liveness. CSRF on mutations. Return 201 and Location for create, 200 for reads and edits, 204 for deletes, 202 and operationId for queued jobs. Errors use problem+json with status, code, fieldErrors and traceId. Use 400 invalid, 401 expired, 403 denied, 404 missing or foreign, 409 duplicate, 412 stale If-Match, 413 oversized, 415 unsupported, 429 quota with Retry-After, 503 unavailable.

CRUD means GET and POST collection, GET PATCH DELETE /{id}. Lists accept q, status, sort, cursor, limit 1–100 and return items,nextCursor. Use opaque cursor with id tie-breaker. Require Idempotency-Key for imports, submissions and external side effects. Same key and body replays receipt, changed payload returns 409. PATCH accepts only editable changed fields with ETag preconditions.

| Family | Routes and inputs | Result |
|---|---|---|
| auth | GET /csrf, POST /auth/register and /auth/login (email,password,remember), /auth/verify (token), /auth/forgot (email), /auth/reset (token,password), /auth/logout | CSRF token, generic acknowledgement or session/challenge |
| identity | GET /auth/oauth/{provider} and /callback with state and code, POST /auth/totp/enroll, /confirm, /challenge (challengeId,code), GET /sessions, DELETE /sessions/{id} | redirect, one-time enrollment, redacted devices |
| member | GET PATCH /me and /preferences, PUT /goals/{week}, POST /me/password, /me/export, /demo, DELETE /demo and /me | profile, target, private export or removal |
| pipeline | CRUD /applications, GET /applications/{id}/history, CRUD /applications/{id}/notes, GET /trash, POST /trash/{id}/restore | companyName, jobTitle, status required. Confirm similar titles separately. Hard-conflict duplicate company reference |
| files | POST /applications/import multipart CSV with dryRun, GET /applications/export?format=csv or pdf | row errors, import receipt or escaped attachment |
| calendar | CRUD /applications/{id}/rounds, GET /interviews?from&to, GET /rounds/{id}/ics, POST /rounds/{id}/calendar | ordered schedule, ICS or approved sync |
| documents | CRUD /resumes, POST /resumes/{id}/versions multipart PDF or JSON builder, GET /versions/{id}/file, POST /versions/{id}/analysis with applicationId | private stream, alignment and missing skills |
| jobs | GET /jobs and /jobs/{id}, GET /recommendations, GET /bookmarks, PUT DELETE /bookmarks/{id}, POST /jobs/{id}/reports | matched listings, reason receipt |
| practice | GET /questions?category&role, POST /attempts, POST /attempts/{id}/answers and /finish, POST /mocks, POST /mocks/{id}/turns | omit solutions until submission, return points and feedback |
| compensation | CRUD /offers, POST /offers/compare (ids,weights), POST /salary (base,deductions,currency) | breakdown and estimate |
| insights | GET /dashboard, /analytics?from&to, /activity, /search?q | scoped aggregates with nullable rates |
| delivery | GET /notifications, PATCH /notifications/{id}, PUT /preferences/notifications, POST /approvals, POST /messages with approvalId | read state, delivery receipt |
| AI | CRUD /conversations, POST /conversations/{id}/messages (task,text,consentId,resourceIds), GET /operations/{id}, DELETE /conversations | asynchronous result or disclosed fallback |
| operations | GET /health/live, internal GET /health/ready, authenticated POST /internal/tick | minimal health or claimed count |
| admin | GET /admin/users, PATCH /admin/users/{id}/state, CRUD /admin/jobs, /admin/questions, /admin/tests, /admin/announcements, GET PATCH /admin/reports/{id}, GET /admin/reports, /admin/logs, /admin/usage, GET PUT /admin/quotas | privileged metadata only, audit every change |

Example creation body {"companyName":"Cedar Kite Labs","jobTitle":"Backend Associate","status":"Applied","submittedAt":"2026-12-09T09:00:00+05:30"}. Response adds id, version and timestamps. An edit {"status":"Interview"} records one milestone regardless of subsequent rounds.

## Implemented development subset

The routes above are the target. The current client uses GET /api/v1/csrf before writes. Send the returned token using headerName and retain the session cookie. POST /api/v1/auth/register accepts name, email and password as JSON and returns 201. Login is POST form-urlencoded email and password to /api/v1/auth/login. Logout is POST /api/v1/auth/logout. Both return 204 on success. GET and PUT /api/v1/me read and replace onboarding fields name, skills, preferredRole, weeklyGoal, timezone and currency.

### Applications in the signed-in pilot

All paths below use /api/v1 and the authenticated owner's scope. See [tracker guide](../docs/pipeline.md) for date and metric semantics.

- GET /applications returns an array and X-Total-Count. Use offset (default 0), limit (1–100, default 50), q, status, priority, workMode, source, from, to, trash and sort (recent, newest, oldest, company, deadline, followUp, priority or salary).
- POST /applications creates a record. GET /applications/{id} reads it. PUT /applications/{id} replaces editable fields with integer If-Match revision. A stale write returns 412. On 409 SIMILAR_ROLE retry with confirmDuplicate=true after confirmation. DUPLICATE_REFERENCE cannot be overridden.
- Required fields are companyName, jobTitle and status. Optional fields are reference, submittedOn, location, notes, description, requiredSkills, postingUrl, companyWebsite, deadline, workMode, employmentType, experience, salaryMin, salaryMax, currency, recruiterName, recruiterEmail, recruiterPhone, source, resumeVersion, priority, followUp, rating and tags. Use ISO dates, annual decimals and integer ratings from 1 to 5. GET /resume-versions lists labels.
- GET /applications/{id}/history returns event, status, revision, changed_at, previous_status and changed_fields newest first. DELETE /applications/{id} accepts optional If-Match. POST /trash/{id}/restore works for less than 30 days. Hourly cleanup removes expired rows and import receipts.
- GET /applications/export accepts list filters and streams CSV. POST /applications/import accepts multipart file with UTF-8 headers matching editable field names, up to 1 MiB and 500 rows. Preview defaults to dryRun=true. Submit dryRun=false with UUID Idempotency-Key and confirmDuplicate=true only for approved warnings. Inspect rows, imported, errors and warnings. An identical retry replays the receipt. Reusing its key with different contents returns 409.
- GET /dashboard returns submitted, active, interviewed, offers, shortlisted, selected, rejected, success, interviewRate, offerRate, weekly, goal, progress, today, statuses, activity, due, daily and monthly. Rates are nullable percentages.

GET /health/live checks process liveness.

### Account access update (V3)

All writes below require a fresh CSRF token and the corresponding session cookie. Code requests use the development mailbox described in the README. Account creation returns 201 with pending verification. Unverified sign-ins return 401.

| Method and path | JSON input | Result |
|---|---|---|
| POST /api/v1/auth/resend | email | 202 for valid requests |
| POST /api/v1/auth/verify | token | 204 when the pending account is activated |
| POST /api/v1/auth/forgot | email | 202 for valid requests, even if there is no account |
| POST /api/v1/auth/reset | token, password | 204 after password replacement and session revocation |
| GET /api/v1/sessions | none | Current user's active session IDs, start and expiry times, currentSession flag |
| DELETE /api/v1/sessions/{id} | none | 204 or 404 for missing or foreign sessions |

A code is 43 URL-safe characters and only its SHA-256 digest is stored in the database. Expired, reused and wrong-purpose codes return 400. A replacement invalidates the previous code for that purpose. Repeated requests during the first minute return 202 without creating a new message. Passwords must have at least 12 characters and fit within 72 UTF-8 bytes. A rejected session receives 401 on its next protected request.

### Sign-in controls (V4)

Password login returns 204 on complete authentication or 202 for a pending second factor. Send a fresh CSRF token and the same session cookie with POST requests. A pending session has no private API access. Login throttling returns 429 and a Retry-After header.

| Route | Input | Output |
|---|---|---|
| GET /api/v1/auth/providers | None | Enabled provider names |
| GET /api/v1/security | Authenticated | available, enabled, linked |
| POST /api/v1/security/enroll | password | Manual setup key |
| POST /api/v1/security/confirm | code | Eight recovery codes, shown once |
| POST /api/v1/security/disable | password, code | 204 |
| POST /api/v1/sessions/challenge | code | 204 and rotated session identifier |
| POST /api/v1/security/link/{provider} | password | 204 and a five-minute linking intent |
| POST /api/v1/security/unlink/{provider} | password | 204 |
| GET /oauth2/authorization/{provider} | Browser redirect | Provider consent screen |

Provider callbacks use /login/oauth2/code/{provider}. See docs/sign-in.md for scope and setup. V4 adds factors, recovery_codes, oauth_accounts and sessions.pending. Pending logins are hidden from the active session list and are revoked by a password reset.

### Profile and privacy update (V5)

GET /api/v1/me includes the read-only email and onboarded flag. PUT /api/v1/me replaces editable profile fields. Along with name, skills, preferredRole, weeklyGoal, timezone and currency, the client sends theme (system, light or dark), phone, location, education, qualifications, experience, preferredLocations, expectedSalary, employmentStatus, github, linkedin, portfolio and photo. The photo is a PNG data URI or null. The salary is a nonnegative annual amount. Omitted optional fields are cleared.

Password login accepts an optional form field remember=true. A completed remembered session receives a seven-day persistent cookie. Active session rows expose the remembered flag. A session cookie and a CSRF token are required for each mutation below.

| Route | Input | Result |
|---|---|---|
| GET /api/v1/me/alerts | None | Up to 20 unread browser alerts with ID and creation time |
| POST /api/v1/me/alerts/{id}/read | None | 204 or 404 for missing or foreign alerts |
| POST /api/v1/me/samples | None | 204, creates examples only if none exist |
| DELETE /api/v1/me/samples | None | 204, removes only the caller's sample records |
| POST /api/v1/security/export | password, code if enrolled | Private JSON attachment with no-store cache policy |
| POST /api/v1/security/delete | password, code if enrolled, confirmation equal to DELETE | 204, permanent deletion and session invalidation |

The current export is synchronous. Large-account streaming, asynchronous jobs, deletion across external storage and backup reconciliation remain release work.

### Interview rounds

The authenticated owner can GET /interviews?month=YYYY-MM for rounds starting in a profile-local month or omit month for the next 10 scheduled rounds. Set personal=true on the upcoming list to exclude samples. Use applicationId instead to list one application's rounds. GET /interviews/{id} reads one round. POST /interviews accepts applicationId, kind, startsAt (profile-local YYYY-MM-DDTHH:mm), zone (current profile time zone), duration (minutes), state, customTitle, meetingUrl, venue, result, feedback, notes and leads (distinct minutes before start). PUT /interviews/{id} replaces that body on the same application. PUT and DELETE require integer If-Match. GET /interviews/{id}/ics downloads a calendar file. GET /interviews/reminders lists due alerts. POST /interviews/reminders/{id}/read dismisses an alert.

### Private resume library

GET /resumes lists version metadata. POST /resumes accepts multipart file, collection and label. POST /resumes/build accepts the same names plus name, contact, summary, skills, experience, education and projects as JSON text fields. GET /resumes/{id}/file downloads a PDF. GET /resumes/{id}/pages/{page} returns a PNG with 1-based indexing. POST /resumes/{id}/match accepts keywords separated by commas or newlines and returns matched, missing and nullable score. DELETE /resumes/{id} refuses linked files. PUT /applications/{id} continues to accept resumeVersion as the owner's label. Operations require the signed-in session and changes require CSRF.

### Discovery

GET /jobs accepts view (explore, recommended or saved), q, location, level, type, minSalary (annual in account currency), offset and limit (1–50). Returns items, total, savedCount, limitSaved, source, lastSync, feedState and preferences. GET /jobs/{id} returns details. PUT or DELETE /jobs/{id}/saved toggles an idempotent private bookmark. POST /jobs/{id}/report accepts category. PUT /jobs/preferences accepts level, alerts and threshold (0–100). GET /jobs/daily returns top recommendations and an optional in-app alert count. POST /jobs/daily/read dismisses today's digest. All requests require authentication. Mutations require CSRF.

### Preparation

All routes use /api/v1/prep and a verified session. GET /summary returns tracks, topic progress, available tests and the best points earned per test divided by all available points. GET /questions accepts category, role, topic, q, state, offset and limit. GET /questions/{id} includes guidance and the current user's saved answer. PUT /questions/{id} saves answer and state (Review or Ready). DELETE /questions/{id} resets personal practice. GET /tests/{id} lists prompts and choices without solutions. POST /tests/{id}/submit requires a UUID Idempotency-Key and JSON answers keyed by item number with choice indices 0–3. A replay returns the prior result. Reusing a key with a different test or answers returns 409. GET /results accepts offset and limit. GET /results/{id} returns the owner's graded choices and explanations. List responses contain items and total. Writes require CSRF.

### Offers and analytics

GET /offers accepts offset and limit (1–50) and returns items, total, weights and today. GET /offers/{id} returns one record. POST /offers creates an offer. PUT /offers/{id} and DELETE /offers/{id} require the numeric revision in If-Match. Fields are company, title, currency, ctc, base, bonus, deductions, benefits, location, relocation, workMode, deadline, applicationId and ratings. Money is annual in full currency units. POST /salary accepts currency, base and deductions. PUT /offers/weights stores a complete weights map. POST /offers/compare accepts ids (2–5 distinct private IDs) and returns items with current scores. All require authentication and mutations require CSRF.

GET /analytics accepts optional inclusive submission dates from and to. It returns totals, company/source/resume breakdowns, skills, weekly and monthly cohorts, and the current weekly goal. Application JSON and CSV now accept firstResponseOn alongside an explicit submittedOn. GET /dashboard uses the same definition of milestones.

### Career assistant pilot

GET /api/v1/assistant returns the local processing mode, remaining daily requests, user-local date and up to 20 recent turns with offset pagination. POST /api/v1/assistant requires CSRF and a UUID Idempotency-Key. JSON includes task, prompt, optional applicationId and resumeId, optional useProfile and useMetrics flags and consent for selected records. mock and voice start three rounds. answer requires parentId and position (1–3) and a typed answer, with no additional private context. Responses return a stored turn. DELETE /api/v1/assistant clears all history without resetting usage. GET /api/v1/assistant/{id} returns a scoped turn. 409 indicates conflicting replay or an already answered round. 429 indicates that day's limit. Guidance and drafts are local. There is no sending endpoint.

### Operations under /api/v1

GET /notifications returns preferences, unread count, notices, mailbox availability and admin eligibility. GET /notifications?offset=20 reads another page. PUT /notifications/preferences accepts enabled, daily, weekly, email, hour, early, late and follow. POST /notifications/{id}/read marks one owner-scoped item read. Interview alerts keep the existing reminders contract.

GET /admin/{section}?offset=0 returns overview or 20 rows from users, jobs, reports, questions, aptitude, announcements or logs. POST /admin/{action} accepts a target id for moderation or a typed creation payload for announce, question, test or limits. Require CSRF and an active, MFA-confirmed administrator for changes. Invalid input returns 400, denied access 403 and stale targets 409. Acceptance checks cover unauthorized access, session revocation, quota enforcement, deduplication, ownership, timezone and signed-in browser navigation.

## Implemented account flows

GET /api/v1/auth/register returns localMailbox and, when enabled, email=true with gmail=true for Gmail or gmail=false for Brevo. GET /api/v1/auth/providers lists configured client names. GET /oauth2/authorization/google starts OIDC with PKCE. The callback is /login/oauth2/code/google. Authenticated users reach /api/v1/me and their own /api/v1/dashboard after onboarding.

POST /api/v1/auth/register accepts name, email and password (201). POST /api/v1/auth/resend and /forgot accept email (202). POST /api/v1/auth/verify uses token and /reset uses token and password (204). Use JSON except for form-encoded login (204, or 202 for a second factor). Obtain the CSRF header and token from /api/v1/csrf. New accounts await verification. Codes are single-use. Delivery requires local mail or explicitly enabled Brevo or Gmail. See [provider setup](../docs/hosted-accounts.md).
