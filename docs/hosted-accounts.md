# Hosted account pilot

The React app and Spring Boot share the Render origin. Keep the Sites demo separate. The pilot requires a working Neon connection and a stable private MFA key. A healthy database alone does not establish that email or OAuth works.

## Configure the providers

1. For Gmail, follow [Gmail setup](gmail.md) and omit the two BREVO variables below. Otherwise, in [Brevo](https://app.brevo.com/), verify a sender you control, finish any required domain authentication and confirm transactional sending is active. Generate a dedicated API key in SMTP & API → API Keys. Use the free plan only. If sender verification or activation fails, leave delivery disabled. Never give the application your mailbox password.
2. In [Google Auth Platform](https://console.cloud.google.com/auth/clients) select a project and configure Branding and Audience. For external testing add your test accounts under Audience. Create a Web application client with the exact redirect URI below. Use separate clients for production. Keep the app in testing until launch checks pass.

```text
https://careerflow-staging.onrender.com/login/oauth2/code/google
```

3. In Render open the existing web service → Environment → Edit. Add the following server variables. Preserve JDBC_URL, DB_USER, DB_PASSWORD and CAREERFLOW_MFA_KEY. Use private dashboard values only. Keep secrets out of React, GitHub, build arguments, chat and screenshots.

| Variable | Value |
|---|---|
| APP_ORIGIN | https://careerflow-staging.onrender.com |
| GOOGLE_CLIENT_ID | Web client ID |
| GOOGLE_CLIENT_SECRET | Web client secret |
| BREVO_API_KEY | Dedicated API key |
| BREVO_SENDER_EMAIL | Exact verified address |
| ACCOUNT_EMAIL_ENABLED | true |
| ACCOUNT_EMAIL_DAILY_LIMIT | Optional, default 200, maximum 250 |

4. Save only, then use Manual Deploy → Deploy latest commit on the service. The new build must include V15. Check /health/ready, /api/v1/auth/register for email=true and /api/v1/auth/providers for google. These are configuration checks. Verify delivery and callback separately. Disable ACCOUNT_EMAIL_ENABLED to close new email and Google registrations and recovery. Remove both Google credentials to disable Google sign-in. Existing passwords continue working.

## Test with controlled inboxes

- Use an address you control. Register with a unique password, paste the newest verification code within 24 hours, then sign in. Complete the four profile steps. Save a fictional application and confirm it persists after signing out and in again.
- Use Forgot password and paste the latest reset code within 15 minutes. Set a new password. Confirm the old password and old sessions no longer work. Second factors remain enabled.
- In a private browser, use Continue with Google with a different verified Gmail or Google Workspace test identity. Complete onboarding and confirm the first account's application is absent. Return with the same Google identity to check persistence. To set a password for security settings use Forgot password. For an existing email account sign in by password and use Security to connect Google. Other Google addresses must register by email and then link Google.
- To test sender recovery, check Gmail Sent and bounce notices or Brevo transactional logs for accepted, bounced or blocked messages. Wait 60 seconds between requests. Request a new code if the service restarted during delivery. Never share a code or include real applicant information in a pilot.

## Delivery boundaries

Only registration, resend and password recovery requests dispatch a code. The recipient address and message containing the one-time code are transmitted to the selected provider over HTTPS. No outbound reminders, recruiter messages or AI services are enabled. Only the code digest persists in verification_tokens. One delivery runs asynchronously after transaction commit. An uncertain outcome is never automatically replayed. Pending work can be lost on restart. Request a new code to recover.

Migration V15 creates account_mail_budget, a single row for serializing reservations, and account_mail_usage. Each UUID reservation records an optional user foreign key, timestamp and queued, accepted, failed or obsolete state. Deletion clears the user reference. Rolling 24-hour limits are 10 codes per user and the configured service budget. Expired reservations are pruned on subsequent sends. A provider acceptance does not guarantee inbox delivery. Monitor quotas shared with other apps and keep paid upgrades disabled.

Use a separate production deployment after real provider tests, recovery checks and privacy review. The local profile remains restricted to loopback and never sends via either provider.
