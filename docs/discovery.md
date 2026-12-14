# Find jobs

Open **Find jobs** in the signed-in sidebar or mobile menu. **Explore** searches a shared snapshot by company, title, detected skill, eligibility location, job type and level. The salary filter uses the advertised annual upper bound in your profile currency. It excludes hourly pay and other currencies. Remote does not guarantee eligibility. Verify the requirements, deadlines and compensation on the source page.

**Details** shows the description, source and a breakdown of your match. **Apply on Jobicy** opens the original page. **Track application** opens a prefilled Saved draft. Review the details and save it manually. Tracking and bookmarking never send a job application.

**Saved jobs** retains bookmarks even when a position leaves the snapshot. Unavailable jobs cannot be opened for application through the library. A role dropping from the 100 most recent results may still be open at the employer. **Report a suspicious job** records one private category per account and listing and removes the listing from that user's recommendations. Reports are stored for later administrative review. This pilot has no staffed moderation or automatic provider reporting.

## How recommendations work

Set skills, preferred roles, locations, annual salary and currency in Profile. Set your target job level in **Matching and alerts**. The score measures stated preferences only. It cannot estimate hiring probability.

| Factor | Points | Rule |
|---|---:|---|
| Skills | 45 | Rounded fraction of detected skills present in profile |
| Experience | 20 | Target level is among listed levels |
| Role | 15 | Title contains a preferred role phrase |
| Location | 10 | Eligibility contains a preferred location or says Anywhere |
| Salary | 10 | Annual upper bound meets target in the same currency |

Missing or incomparable factors contribute no points and reduce the displayed number of assessable points. If there is nothing to compare, the score is unavailable. Skills come from a fixed vocabulary applied to listing text and may include optional skills. Location comparison uses explicit phrases without city-to-country inference. Enter India alongside your preferred Indian cities to match country-wide opportunities.

Recommendations rank positive scores and break ties by publication time. The dashboard shows up to three roles. You can opt in to a daily in-app summary with a minimum score. Dismissing it suppresses the summary for the rest of the profile-local date. It can include previously seen roles on the next day. Delivery requires opening the workspace. No email is sent.

## Configure the pilot

Choose one mode before starting Spring Boot. Use separate disposable databases for fictional and live data.

| Environment | Effect |
|---|---|
| JOBICY_ENABLED=true | Public remote feed with no credentials or payment integration |
| JOBS_DEMO=true | Five fictional roles for testing with external application links disabled |
| Both absent | No network refresh. Existing snapshots remain valid until their cutoff. |
| SAVED_JOB_LIMIT | Server quota, default 500, configurable downward to 1 |

The adapter fetches [Jobicy's public API](https://jobicy.com/jobs-rss-feed) without private data, credentials or referral parameters. Public listings credit Jobicy and application links point to the original Jobicy URL. A single development server requests up to 100 remote roles shortly after launch and hourly thereafter. It skips invalid sources, removes duplicate IDs, URLs and similar employer/title/location/type entries, and honors rate-limit retry dates. No HTML is rendered from the feed. Last known listings remain available during temporary errors for at most 24 hours after a successful refresh. New snapshots withdraw absent roles. An explicit expiry also ends availability. Shared scheduling across multiple instances requires coordination before deployment.

The service filters and ranks a bounded snapshot server-side before returning pages of 12. The V9 migration creates the listing, bookmark, report and preference tables. Tests use controlled fixtures. For the [browser suite](pipeline.md#browser-regression-check) set JOBS_DEMO=true on the server. For a separate live check use JOBICY_ENABLED=true, wait for the feed state to show Updated and confirm original source links without applying.
