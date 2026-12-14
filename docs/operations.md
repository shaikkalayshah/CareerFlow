# Operations and notification guide

The signed-in workspace uses Flyway V14. The public fictional demo is separate. No account receives administrator privileges on registration.

## Notifications

Open the bell beside Refresh. The inbox shows announcements, deadlines, follow-ups and summaries. Choose an hour in your profile time zone, two lead times for application and offer deadlines, and a follow-up delay. Save preferences. Defaults are 09:00, three days, one day and seven days respectively. Explicit follow-up dates override the delay. Automatic follow-ups cover unanswered Applied, Under Review and No Response records. The Sunday report compares this week's submissions with your goal.

Interview reminders stay in the existing interview banner. Set their lead times when editing the round. Security alerts remain separate. No automated recruiter messages are sent.

The Spring scheduler begins after one minute, checks active accounts in batches of 100 and runs again one minute after each pass. It processes the current local day, including overdue hours that day. Missed days during outages are not replayed. The owner lock and unique event keys prevent repeated notices for an occurrence. Notices remain in your export until account deletion or withdrawal of the associated announcement. Deadline and follow-up entries are linked to application history.

## Development mailbox

Only the loopback local profile supports opted-in reminder files. No external delivery service is configured. The scheduler processes at most 100 queued items per pass, retries failures up to three attempts and caps successful previews at ten per user per local day. The preview directory is under the server user's .careerflow/mail/previews folder. Files contain reminder text. Use fictional records, restrict filesystem access and clear the development mailbox after testing. Account deletion does not erase files outside the database. No email provider, purchasing or production routing is enabled.

## Administrator access

A database operator should verify the intended account and have its owner enroll in two-factor authentication under Security. Run the following parameterized SQL in the target environment, binding the verified user UUID. Check that exactly one row was added. Never share passwords or recovery codes.

```sql
insert into administrators(user_id)
select u.id from users u join factors f on f.user_id=u.id
where u.id=:verified_user_id and u.verified_at is not null and u.account_state='ACTIVE';
```

Sign out, sign in and complete the second factor. Open **Notifications → Administration**. To revoke the grant, delete the corresponding administrators row. Each admin request checks the grant, enabled factor and completed session. Removing sessions for that user also forces sign-in. Administrators can view account email and state. The console provides no access to private applications, resume files, answers or conversations.

- **Users** suspends verified accounts and revokes their sessions and reset tokens. Reactivation requires a new login. Other administrators and pending registrations are protected.
- **Listings** hides or restores provider records. **Reported jobs** groups reports without exposing the reporter. Resolution closes all open reports for the listing. Hiding and resolution are independent.
- **Interview questions** adds and archives questions. **Aptitude** adds single-question tests. Archive a test to replace it while preserving graded attempts.
- **Announcements** publishes an in-app message for enabled users on the next scheduler pass. Delivery to new recipients lasts 30 days. Withdrawal removes existing copies.
- **Overview** adjusts ceilings for future usage. Previously stored items are retained. Deployment ceilings ASSISTANT_TEXT_LIMIT, ASSISTANT_VOICE_LIMIT, RESUME_LIMIT and SAVED_JOB_LIMIT still apply.

## Monitoring and QA

The overview checks database connectivity on each successful load. API counts, mean time, HTTP 5xx counts and job feed request counts reset on process restart. Assistant usage is aggregated from retained keys. System log records actions and aggregated failures for 30 days. The public liveness endpoint is /health/live. Independent uptime monitoring, external incident paging, production email and recovery guarantees remain pending.

Run Maven verify in server and npm test plus npm run build in web. The browser workflow checks the ordinary member inbox against PostgreSQL. Admin API tests use H2, a test grant and real MFA challenge completion. Admin React tests use simulated API responses. Production provisioning and a physical-device admin walkthrough remain unverified.
