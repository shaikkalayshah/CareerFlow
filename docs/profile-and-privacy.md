# Profile, onboarding and privacy

These features run in the signed-in React and Spring Boot workspace. See the [local setup instructions](../README.md#run-locally). Use fictional information for testing. The public demo runs separately and has no account database.

## Set up your workspace

1. Register, verify your email in the local test mailbox and sign in. Start with your name and optional contact information. The verified email is read-only.
2. Select skills or type comma-separated values. You can include education, qualifications, employment status and experience.
3. Select one or more target roles, then enter preferred locations and an optional annual salary. Enter the full amount in the selected currency. For example, enter 600000 for ₹6 LPA.
4. Set the weekly application goal, time zone and theme. Choose device settings to follow operating system changes. Optionally add three fictional applications.
5. Save to open the workspace tour. Use **Workspace guide and sample data** to reopen the tour or remove all sample records. Removal includes edited and recycled samples but leaves user-created records intact.

Reopen **Profile** to edit saved fields. Setup progress is saved on the final step. The photo picker accepts PNG and JPEG up to 5 MB. The client crops a centered 192-pixel square and sends a PNG. The server bounds the PNG dimensions, decodes and re-encodes it before saving it as private profile data. No remote avatar URL is fetched. GitHub and LinkedIn links must use their respective HTTPS hosts. Portfolio URLs require HTTPS.

## Sign-in protection

**Remember me** is optional for password sign-in. With it selected, the session cookie persists across browser restarts for up to seven days. If a second factor is enabled the cookie becomes persistent only after verification. Revocation, logout, expiration and loss of server-side session state still end access. Keep the box unchecked on shared devices.

After the first successful sign-in, a browser without a recognized device cookie triggers an in-app alert. The opaque 30-day device cookie cannot authenticate a user. The database stores a per-user digest and last-seen time. The check is a browser-recognition heuristic. Clearing cookies or switching profiles can also trigger alerts. No IP address or user-agent string is saved in the device records.

The workspace checks alerts at sign-in and when the window regains focus. Choose **Review sessions** to revoke other sessions. If a sign-in is unfamiliar, reset your password. No alert email or push notification is sent.

## Download or delete

Open **Privacy**. Both actions require the current password and, if enabled, a fresh authenticator or unused recovery code. A recovery code used for export cannot be reused for deletion.

- **Download data** creates a JSON file of the account, profile and photo, active and recycled applications, application events, linked provider IDs, session times, device dates, security alerts and factor enrollment date. Keep the file private. It excludes password hashes, cookie identifiers, setup secrets, verification codes and recovery codes.
- **Delete account** requires typing DELETE and confirming the browser dialog. It permanently deletes the account and its related rows in the active database, ending access from all sessions. It leaves unrelated accounts untouched. Linked provider accounts continue to exist at those providers. No recovery window applies to account deletion.

The pilot has no external backup or mail integration. Downloaded copies and local test mailbox files are outside the application database. Remove local test messages after use. Future production backup restoration must apply deletion records before access is reopened.
