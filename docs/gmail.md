# Gmail delivery for the staging pilot

This replaces Brevo for requested registration, resend and reset messages. No SMTP, mailbox password, paid upgrade or custom domain is needed. Users sign in with the normal Google login client. Only the operator authorizes sending. Use a dedicated test mailbox because recipients can see the sender address and Gmail stores copies of codes in Sent. Restrict access and review mailbox retention before launch.

1. In a separate Google Cloud project for the pilot sender, [enable Gmail API](https://console.cloud.google.com/apis/library/gmail.googleapis.com). Configure Google Auth Platform with an external testing audience and add the sender as a test user. In Data Access add only https://www.googleapis.com/auth/gmail.send for the mailer.
2. In [Clients](https://console.cloud.google.com/auth/clients) create a Web application named CareerFlow Mail. Its authorized redirect URI is exactly https://developers.google.com/oauthplayground without a trailing slash. Store its ID and secret privately. Keep the CareerFlow sign-in client and its Render callback separate.
3. In [Google OAuth Playground](https://developers.google.com/oauthplayground/) open settings. Use server-side flow, offline access, consent and **Use your own OAuth credentials**. Enter the mail client ID and secret. In Step 1 enter only the gmail.send scope URL above. Choose Authorize APIs with the dedicated sender mailbox. Check that the permission is send-only. Exchange the code in Step 2 and store the refresh token securely. Avoid sharing the screen, tokens or download. Remove the Playground redirect from this client after provisioning and restore it only when renewing.
4. In Render → careerflow-staging → Environment add these values alongside the existing database, MFA and Google login settings in the [hosted guide](hosted-accounts.md).

| Variable | Value |
|---|---|
| ACCOUNT_EMAIL_PROVIDER | gmail |
| ACCOUNT_EMAIL_ENABLED | true |
| GMAIL_SENDER_EMAIL | Exact authorized sender address |
| GMAIL_CLIENT_ID | Mail client ID |
| GMAIL_CLIENT_SECRET | Mail client secret |
| GMAIL_REFRESH_TOKEN | Refresh token from Step 2 of Playground |
| ACCOUNT_EMAIL_DAILY_LIMIT | 20 for initial testing |

5. Save only and manually deploy latest main. Check /api/v1/auth/register for email and gmail both true. This checks configuration only. Run the controlled registration, recovery, Google and dashboard tests in the hosted guide. Confirm Gmail delivery in the recipient inbox. Never paste secrets into logs, GitHub or chat.

## Limits and failure recovery

External Testing grants for gmail.send normally expire after seven days. The OAuth Playground default credentials have a shorter lifetime, so use your own client. Renew via Step 3, update Render and redeploy. A revoked grant or sender quota can stop delivery even if configuration checks pass. Disable ACCOUNT_EMAIL_ENABLED if delivery breaks. No automatic retry or fallback to another sender occurs. Never reuse login credentials for sending. For sustained public use review Google's production requirements and mailbox limits or switch to a verified transactional provider.

[Token lifetime](https://developers.google.com/identity/protocols/oauth2#expiration) · [Gmail API](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/send)
