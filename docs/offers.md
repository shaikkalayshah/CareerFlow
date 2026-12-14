# Offers, salary and analytics

Use **Offers** or **Analytics** in the signed-in workspace. On mobile open the menu first. Use fictional information during the pilot.

## Record an offer

Use **Add offer** and optionally select a submitted application. Linking fills in employer and role details. Enter annual total compensation (CTC), fixed base pay, potential bonus, estimated annual deductions, benefits, work mode, location, relocation and acceptance deadline. Use INR, USD, GBP or EUR. For INR, switch between rupees and lakhs per annum. One LPA equals 100,000 rupees. Changing currency does not perform an exchange.

CTC is the total supplied by you. The bonus is displayed separately and is not added again. Estimated annual take-home is fixed annual base minus the annual deductions you supply. Monthly take-home divides that difference by 12, rounded to two decimal places. For example, ₹6 lakh base less ₹60,000 of annual deductions gives ₹45,000 per month. Leave deductions blank for no estimate. Enter zero only if you intend to assume zero deductions. The calculator does not determine tax, insurance, retirement contributions or payroll rules. Calculator-only values are not saved.

Use **Edit offer** to revise details. A stale revision requires refreshing before editing again. Deletion permanently removes that offer and its personal ratings. It leaves the application intact.

## Compare two to five offers

Rate each criterion from 1 to 5 based on your priorities. Use **Adjust weights** to change the starting weights. The defaults give pay 25, growth 20, work-life balance 15, location 10, reputation 5, benefits 10, job security 5 and technology and role fit 10. Each weight accepts 0–100 and the total must be positive. A zero weight excludes that criterion. The result is 100 times the sum of weighted ratings divided by five times the sum of weights, rounded to one decimal. Missing ratings on any included criterion leave the score unavailable. Retaining amounts in the original currency avoids implied exchange rates.

Select the offers using their checkboxes and choose **Compare**. Scroll the comparison horizontally on small screens. A score reflects only your judgments. It does not estimate hiring probability or replace independent assessment.

## Interpret analytics

Submission date filters are inclusive. The current Monday-to-today goal uses your time zone independently of those filters. Edit the goal through Profile. Archived samples, recycled records and unsubmitted roles are excluded. Each application counts once per milestone. Multiple completed interview rounds and linked offers never multiply conversions.

- Success is the percentage of submissions resulting in offers.
- Interview conversion divides applications reaching interviews by submissions.
- Offer conversion divides applications receiving offers by applications reaching interviews. A direct offer can take the rate above 100%.
- Offer history or a currently linked offer qualifies an application. Unlinking or deleting the only linked offer removes its contribution unless an offer milestone exists in the application history. Saving an offer never changes an application stage. Standalone offers do not enter conversion metrics.
- First-response time uses the calendar days between explicit application and first employer response dates. Only recorded responses enter the average. A same-day response counts as zero. Enter both dates on the application form or use submittedOn and firstResponseOn in CSV.
- Group results by company, application source, linked resume label, week or month of submission. Weekly and monthly charts show up to six active periods. Periods with no submissions have no row. Resume and source labels reflect the current application record.
- Skills come from recorded requirements. Commas, semicolons and line breaks separate terms. Each distinct skill counts once per submission, ignoring letter case. The denominator is all submissions in the date range.
- A dash means the calculation is unavailable. No AI service is used.

## Developer notes

Flyway V12 introduces owner-scoped offer tables and the application_outcomes view used by both dashboard and analytics. Account JSON exports include offer data. Run Maven verification in server and npm test and npm run build in web. The [browser regression suite](pipeline.md#browser-regression-check) uses a disposable local PostgreSQL database with JOBS_DEMO=true. It exercises calculation, application linking, ratings, comparison and date filters. Production load testing and automated offer reminders are separate release tasks.
