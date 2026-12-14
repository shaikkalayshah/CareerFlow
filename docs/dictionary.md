# Logical schema and data dictionary

Draft for PostgreSQL review. Each row has an implicit UUID id primary key, created_at and updated_at UTC timestamps. The second column lists required foreign keys by target table name, with ? for optional. Use singular target_id as the column name. The third column lists business fields. Unmarked fields are bounded text. Types are d date, t UTC timestamp, n decimal, i integer, b boolean, j validated JSON, x encrypted bytes. A trailing ? indicates nullable. U lists unique key groups, with + separating columns and commas separating groups. Owner means users_id, implemented as user_id. Child rows inherit owner by composite FK and also store it directly. A child of a public catalog retains its explicit owner. Public catalog access is read-only for members. Never expose server-only attributes through generic serializers.

## Identity
| Entity | References | Fields and purpose | U |
|---|---|---|---|
| users | | normalized_email password_hash? state verified_at:t? deletion_at:t? | normalized_email |
| roles | | code | code |
| user_roles | users roles | granted_at:t | owner+role |
| sessions | users | token_digest device_label network_digest remembered:b expires_at:t revoked_at:t? last_seen:t | token_digest |
| oauth_accounts | users | provider subject scopes:j refresh_token:x? | provider+subject |
| verification_tokens | users | purpose digest expires_at:t used_at:t? | digest |
| factors | users | kind secret:x? recovery_digest? last_step:i? confirmed_at:t? | |
| consents | users | purpose provider policy_version scope:j granted_at:t revoked_at:t? | |
| profiles | users | name photo_key? phone? location? qualifications? employment_status? github? linkedin? portfolio? onboarding_step | owner |
| preferences | users | timezone currency locale theme roles:j locations:j expected_annual:n? years:n? | owner |
| skills | | label aliases:j | label |
| user_skills | users skills | proficiency? | owner+skill |
| education | users | institution qualification start:d? end:d? | |
| experience | users | employer title start:d end:d? description? | |
| user_goals | users | week_start:d target:i | owner+week_start |
| demo_batches | users | fixture_version expires_at:t? | |
## Pipeline
| Entity | References | Fields and purpose | U |
|---|---|---|---|
| companies | users | name normalized_name website? rating:n? | owner+normalized_name |
| applications | users companies resume_versions? job_listings? demo_batches? | title status description? posting_url? submitted_at:t? deadline:t? location? mode? employment_type? experience? salary_min:n? salary_max:n? currency? recruiter_name? recruiter_email? recruiter_phone? source? priority? follow_up_at:t? reference? first_response_at:t? deleted_at:t? version:i | owner+company+reference when present |
| application_skills | applications skills | required:b | application+skill |
| application_history | applications | event from_status? to_status? occurred_at:t change_set:j sequence:i | application+sequence |
| application_notes | applications | body | |
| tags | users | label | owner+label |
| application_tags | applications tags | | application+tag |
| interviews | applications | label | |
| interview_rounds | interviews | sequence:i type custom_label? starts_at:t timezone minutes:i meeting_url? venue? status result? notes? calendar_event_id? | interview+sequence |
| interview_feedback | interview_rounds | feedback next_steps? | |
| resumes | users demo_batches? | label | |
| resume_versions | resumes | sequence:i object_key? bytes:i digest scan_state builder_data:j? | resume+sequence,object_key |
| resume_analysis | resume_versions applications? | keywords:j matched:j missing:j score:n? feedback? | |
## Discovery and practice
| Entity | References | Fields and purpose | U |
|---|---|---|---|
| job_listings | | provider external_id fingerprint employer title description url location? mode? type? min_years:n? max_years:n? salary_min:n? salary_max:n? currency? expires_at:t? state attribution? | provider+external_id |
| job_skills | job_listings skills | | listing+skill |
| saved_jobs | users job_listings | saved_at:t | owner+listing |
| job_matches | users job_listings | score:n? components:j coverage:n model_version | owner+listing |
| job_reports | users job_listings | reason state | |
| questions | | category role skill? prompt choices:j? solution rubric:j max_points:i published:b | |
| aptitude_tests | | title duration_minutes:i | |
| test_questions | aptitude_tests questions | position:i | test+position,test+question |
| test_attempts | users aptitude_tests? | started_at:t finished_at:t? earned:n? possible:n | |
| answers | test_attempts questions | response points:n? feedback? | attempt+question |
| mock_interviews | users applications? ai_conversations? | role mode prompts:j answers:j score:n? completed_at:t? | |
| job_offers | users applications? demo_batches? | employer title currency ctc:n base:n deductions:n? bonus:n? location? relocation? mode? deadline:t? ratings:j status | |
| offer_benefits | job_offers | name annual_value:n? | |
| comparison_weights | users | criteria:j | owner |
## Operations and AI
| Entity | References | Fields and purpose | U |
|---|---|---|---|
| notification_preferences | users | event channel enabled:b offsets:j local_time? weekday:i? | owner+event+channel |
| reminders | users applications? interview_rounds? job_offers? | event due_at:t dedupe_key state | owner+dedupe_key |
| notifications | users reminders? | event_key channel body read_at:t? delivery_state | owner+event_key+channel |
| ai_conversations | users | title expires_at:t | |
| ai_messages | ai_conversations | speaker content expires_at:t | |
| ai_evaluations | ai_messages mock_interviews? | rubric:j score:n? evidence:j expires_at:t | |
| ai_usage | users | local_day:d kind reserved:i consumed:i | owner+local_day+kind |
| activity_logs | users applications? | kind occurred_at:t summary | |
| announcements | users | title body starts_at:t ends_at:t? | |
| audit_logs | users? | action target_digest? result trace_id | |
| api_usage | | provider operation bucket:t requests:i errors:i latency_ms:n | provider+operation+bucket |
| quota_rules | | key limit:i period revision:i | key |
| usage_counters | users? | scope kind window_start:t count:i | scope+kind+window_start |
| outbox | users? consents? | kind payload:x dedupe_key due_at:t lease_until:t? attempts:i state receipt? | dedupe_key |
| approvals | users | action payload_digest approved_at:t used_at:t? expires_at:t | |
| request_keys | users | operation key request_digest response_id? expires_at:t | owner+operation+key |
| error_logs | | trace_id category route_template status:i expires_at:t | |
| backup_runs | | started_at:t finished_at:t? manifest_digest? state expires_at:t | |
## Integrity and retention

Add unique (owner,id) on every owned parent. All private FK joins include owner. Require positive goal, duration and sequence, nonnegative amounts and counts, ordered ranges, valid currency, enums and score bounds. Require either clean private object metadata or builder data for a version. Reserve upload slots under a user lock including pending files. Count each stored PDF version against 20. Mark missing references null. Mask deleted records and resolve restore conflicts before reactivation.

Index all FKs, active applications by (owner,status,submitted_at,id), normalized title and company for search, history by (application,occurred_at), rounds by (owner,starts_at), listings by (state,expires_at), due queue by (state,due_at), session expiry and every purge timestamp. Use a separate migration role. Transactions combine application mutation, history, reminder changes and outbox. Lock version numbers and quota counters atomically. The AI usage ledger is authoritative for AI, other counters track non-AI and global limits.

Cascade private children on hard deletion. Detach optional catalog links and preserve version metadata without PDF content if users remove linked files. Purge trash after 30 days, AI content including mock transcripts and evaluations after 90 days at most, error logs after 30 days. Purge downstream copies and apply deletion manifests before opening restored backups. Retain only anonymized audit events. Batch removal follows parent relationships and explicit batch links for all independently seeded roots.

## Physical migration V5

The signed-in pilot stores education, qualifications and experience as bounded text in profiles. Skills, target roles and preferred locations are comma-separated strings. Contact fields, validated social URLs, a private PNG photo, display theme and optional annual salary live on the same profile. Sessions gain a remembered flag. Applications gain a sample flag.

| Table | Key | Data | Lifetime |
|---|---|---|---|
| login_devices | user_id and fingerprint | SHA-256 digest of account ID and random browser marker, last_seen | Recognized for 30 days after last use. Stale markers pruned at an unfamiliar sign-in |
| login_alerts | id | user_id, created_at, nullable read_at | Until account deletion |

Both tables reference users with cascading deletion. The index on login_alerts covers owner and creation time. Browser markers and password material are excluded from the personal export.

## V7 interview scheduling

Each application owns many interviews through (user_id, application_id). Each interview owns reminder rows through (user_id, interview_id). Both links cascade on permanent deletion. Recycled applications suppress all round access until restored. Interviews use UUID keys, UTC instants, minute durations, kind and optional custom title, state, venue, HTTPS meeting URL, private result, feedback and notes, integer revision and modification time. Reminders have UUID keys, a unique lead in minutes per interview, due instant and nullable read instant. Changes also increment the parent revision and append timeline events. Verify owner isolation, distinct rounds, invalid times, stale writes, reminder uniqueness, calendar privacy and recovery before release.

## V8 private resume library

A user owns resume_versions keyed by user_id and label. Each label can own one resume_files row through a composite foreign key. Applications retain their existing owner and label reference. Files have a UUID key, collection name, immutable integer version within that owner's collection, upload timestamp, byte count, page count, original PDF bytes and extracted text. A separate resume_series counter preserves version numbers after deletion. Deleting the account cascades. Unlink applications before deleting their file. No public storage URLs. Stored bytes count against the database budget.

Acceptance requires private reads and writes, owner-specific counts, malformed and oversized PDF rejection, duplicate label protection, matching with literal skill names and unavailable scores, preview, download, application linking and deletion tests.

## V9 discovery

job_listings is a shared snapshot keyed by provider-prefixed ID. It stores public source details, normalized searchable fields, original URL, annual salary bounds if supplied, publication, provider expiry and a refresh validity deadline. Stale entries are unavailable. A user and a listing uniquely identify a saved_jobs bookmark and a job_reports record. A report has a category, review state and timestamp. job_preferences belongs to one user and stores experience level, in-app alert consent, minimum match and last dismissed local date. Private rows cascade on account deletion. Match details are calculated on demand. The feed never receives profile data.

Acceptance covers duplicate IDs and equivalent roles, stale and expired listings, safe URLs, unknown fields, score weights, private saves and reports, the 500 bookmark cap, consent and date-aware alerts, search and opening a prefilled application.

## V10 interview preparation

practice_questions stores versioned, immutable prompts, topic, category, difficulty and guidance. practice_tracks pairs a role with each relevant topic. User and question jointly identify a practice_review containing a private answer, review state and update time. Each aptitude_test owns ordered aptitude_items with four choices, a zero-based solution and reasoning. A user's test_attempts have a UUID, unique per-owner request key, test version, earned points, possible points and submission timestamp. Each attempt_answers row references its owner, attempt, test and item by composite keys. Account removal cascades through reviews, attempts and answers. Published questions and test IDs are immutable to preserve past results.

Acceptance covers role and topic filtering, private answer isolation, missing denominators, hidden answer keys, incorrect and duplicate submissions, retake scoring, saved results, account export and responsive keyboard use.

## V12 offers and outcomes

job_offers belongs to one user and contains a UUID, company, title, annual total compensation, base salary, optional bonus and annual deductions, currency, benefits, location, relocation notes, work mode, acceptance deadline, revision and timestamps. An optional offer_links row ties a single offer to one submitted application using owner-qualified foreign keys. Multiple offers can reference a single application. Permanent application removal unlinks offers. offer_ratings stores owner, offer, criterion and a personal 1–5 rating. comparison_weights stores the owner's 0–100 weights. Account deletion cascades. applications.first_response_on is an optional date for an explicitly recorded employer response. The application_outcomes view reduces milestones to one row per submitted application and excludes sample and recycled data.

Acceptance includes private CRUD and comparison, stale revision handling, duplicate linked offers, missing ratings and deductions, zero denominators, incompatible currencies, date boundaries, skill deduplication, CSV transfer and personal export.

## V13 assistant pilot

assistant_usage stores one reservation per owner and UUID request key. local_day and kind (text or voice) enforce daily limits under the existing user lock. assistant_turns references that reservation by owner and request key. It holds the task, typed prompt, response, optional mock question list, creation and expiry instants and the digest for retries. A mock answer references its parent turn and question position. A unique constraint prevents submitting the same round twice. A mock expires as a unit. Clearing history removes the content and preserves daily quota counters. User deletion cascades. No audio, microphone identifiers, raw PDF copies or provider credentials are stored in these tables.

Acceptance covers context consent, role and skills relevance, transparent scoring, lack of invented achievements, owner isolation, expiry, deletion, CSRF, quotas, replay conflicts and permission denial. No external model is enabled.

## V14 operations

Administrators reference users by primary key. Only sessions with mfa_verified set by challenge completion can exercise a grant. The singleton operational_limits stores deployment-wide ceilings. Audit events contain action codes, server-generated targets and nullable actor IDs. No request bodies are logged. Moderation flags preserve listing IDs, reviews and graded attempts.

Each user owns one notification_settings row and many notices. The event_key distinguishes an occurrence by type, target and local date or interview reminder ID. A unique owner and key prevent duplicate generation. Read state and mailbox attempts belong to the occurrence. Announcements are global, with per-user notices. All times are instants except local schedule dates and hours.

```mermaid
erDiagram
 users ||--o| administrators : grants
 users ||--o{ sessions : authenticates
 users |o--o{ audit_events : initiates
 users ||--o| notification_settings : configures
 users ||--o{ notices : receives
 announcements |o--o{ notices : generates
```
