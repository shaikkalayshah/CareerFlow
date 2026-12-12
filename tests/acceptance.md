# Release gates

Run each phase's unit, HTTP, database and UI regressions before starting dependent work. Archive exact command, commit, environment and result. All rows are planned until accompanied by execution evidence.

| Phase | Required checks |
|---|---|
| 1 Identity | Two tenants, suspended member and admin. Test registration, verification replay, reset, OAuth state mismatch, TOTP replay, session revocation and seven-day expiry. Reject forged owner, CSRF, unauthorized profile and export. Verify onboarding persistence and optional sample removal. |
| 2 Pipeline | Exercise all 15 transitions by keyboard and drag, stale update, same employer different role, duplicate reference, import rollback and spreadsheet formula escaping. Recover day 29 and deny day 30. |
| 3 Interviews | Multiple rounds count once. Test DST and Asia/Kolkata, reschedule cancellation, deduplicated retries, ICS escaping, approved Calendar sync. Defaults are interviews −24h/−1h, deadlines and offers −3d/−1d, follow-up +7d, summary 09:00, report Sunday. |
| 4 Documents | Reject 5 MB + 1 byte, 21st upload, malformed PDF, active content and cross-user reads. Verify scan quarantine, private preview, version links, builder export and 3/4 keywords = 75%. |
| 5 Jobs | Deny bookmark 501, suppress expired and duplicate listings, test partial weights and provider outage. Validate attribution and reports. |
| 6 Practice | Test role filters, hidden solutions, partial credit, attempt replay and no denominator. |
| 7 Insights | Three submissions, two interviewed and one offer plus a save give 33.33%, 66.67% and 50%. Verify historical transitions, source and version attribution, weekly boundaries, LPA and mixed-currency safeguards. |
| 8 AI | Test denied consent and microphone, prompt injection in PDF, fabricated claims, grounded STAR feedback, fallback and 90-day deletion. Deny text 21 and voice 4 under concurrency. |
| 9 Operations | Deny email 11, verify no duplicate sends on timeout, quota edit audit, no admin private reads, failure alerts and 30-day log purge. |
| 10 Release | Run dependency and secret scans, require zero known critical findings. Verify Chrome, Edge, Firefox, Safari, iPhone, iPad, Android, Windows and macOS. Test WCAG 2.2 AA with keyboard, screen reader, contrast, zoom and reduced motion. Verify install and offline cache privacy. |

At 100 concurrent users measure cold and warm p95 CRUD and search under 500 ms, field p75 LCP ≤2.5 s, CLS ≤0.1 and INP ≤200 ms. Monitor monthly availability ≥99.9% separately. Require backup restore and rollback evidence, privacy and terms review, provider permissions, public documentation and fictional demo reset before full launch.
