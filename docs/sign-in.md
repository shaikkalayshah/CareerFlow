# Sign-in security • development guide

This guide applies to the Spring Boot service and the React client in `web/`. The public fictional demo is separate. Use disposable accounts for local checks. No client registrations, encryption key or paid services are included.

## Authenticator setup

Supply `CAREERFLOW_MFA_KEY` to the server process as a standard Base64 encoding of 32 random bytes. Keep a stable key in a secret manager. Never use a Vite variable, browser storage, a screenshot or a committed file for the key. Changing it without migrating enrolled secrets breaks authenticator checks.

For a disposable Windows development database, run this in PowerShell **once in the same terminal** before starting the server. The key disappears when the terminal closes. Do not regenerate it for a database containing enrolled accounts.

```powershell
$bytes = New-Object byte[] 32
$generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$generator.GetBytes($bytes)
$generator.Dispose()
$env:CAREERFLOW_MFA_KEY = [Convert]::ToBase64String($bytes)
```

1. Verify your account using the local test mailbox and finish profile setup. Open **Security** and confirm your current password.
2. In an authenticator, add a time-based account manually using the displayed key. Use six digits, SHA-1 and a 30-second interval. The setup window closes after ten minutes.
3. Confirm the current code. Save all eight recovery codes privately before leaving the page. Enabling or disabling the factor revokes other sessions.
4. Sign out and sign in again. Use the next unused code or one recovery code. A pending login expires after five minutes. A password reset keeps the second factor enabled.
5. To disable, supply the current password and a fresh authenticator or recovery code. If both your authenticator and backup codes are lost, there is no self-service bypass.

Encrypted factor secrets use AES-256-GCM with a random nonce and the account ID as authenticated data. The database stores digests of random recovery codes. A consumed time step cannot be replayed. Without the server key, enrollment is disabled. Existing enrolled accounts still require a second factor.

## Provider configuration

Create separate provider apps for development and production. Set `APP_ORIGIN` to the signed-in service's exact HTTPS origin without a path or trailing slash. For a local provider that accepts loopback, use `http://127.0.0.1:8080`. Append the callback path below when registering each redirect. Never point callbacks at the static demo.

| Provider | Server-only configuration | Callback path | Requested scope |
|---|---|---|---|
| Google | GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET | /login/oauth2/code/google | openid profile email |
| GitHub | GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET | /login/oauth2/code/github | read:user |
| LinkedIn | LINKEDIN_CLIENT_ID and LINKEDIN_CLIENT_SECRET | /login/oauth2/code/linkedin | openid profile |

Restart the service. Only configured providers are shown. The development client uses explicit linking. Open **Security**, enter the account password and choose Connect. Complete provider consent within five minutes. Successful linking returns you to sign-in. Choose the linked provider and complete two-factor verification if enabled. To remove a link, choose Disconnect and confirm your password.

Spring Security handles the authorization code exchange, state and PKCE. OIDC clients use Google and LinkedIn subject identifiers. GitHub uses the numeric user ID. With [hosted account delivery](hosted-accounts.md) enabled, a new verified Gmail or Workspace identity can create a personal account. A matching email never merges accounts. Access tokens are discarded after authentication. No external messaging or job permissions are requested.

Provider references include [Google OpenID Connect](https://developers.google.com/identity/openid-connect/openid-connect), [GitHub users](https://docs.github.com/en/rest/users/users), [LinkedIn OpenID Connect](https://learn.microsoft.com/en-us/linkedin/consumer/integrations/self-serve/sign-in-with-linkedin-v2) and [RFC 6238](https://www.rfc-editor.org/rfc/rfc6238).

## Test and release boundaries

The automated tests use fictional settings and mocked identities. They exercise redirects, rejection of invalid state, linking, sign-in, unlinking, replay prevention and session checks. Live code exchange and browser-based authenticator pairing remain to be verified. Before production, validate each provider's consent screen, PKCE support, redirect allowlist, token validation and denial flow with real registered clients.

The single-process throttle counts attempts in one-minute windows. Limits are 8 password attempts per normalized email, 60 account-related POST requests per direct client address and 10 security or challenge POSTs per session. The bounded in-memory counters reset at restart. A reverse proxy may cause users to share an address. Configure trusted proxy handling and a shared counter before scaling out. Automated tests use disposable fixtures, never live credentials.
