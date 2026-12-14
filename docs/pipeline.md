# Track your applications

Run the signed-in development app using the [local setup](../README.md#run-locally). Use fictional data. The public demo is independent.

1. Select **Add application**. Enter the company, job title and status. Use **Saved** without a submission date for a role you are considering. Other statuses default to today in your profile time zone. When editing, a blank date preserves an existing submission.
2. Enter annual salary amounts in the chosen currency. For ₹6 LPA enter 600000. Salary sorting uses raw upper bounds without currency conversion. Link private PDFs by choosing a version label. See the [resume guide](resumes.md).
3. Open **Applications** and select List, Table or Board. Search by role, company, location, skills, tags, recruiter name, reference, source or notes. Under More filters narrow results by application date, work mode, priority or source.
4. Drag a card between columns or use its status selector. The board shows 100 records per page. List and table show 20. Open the job title and select **Timeline** for revisions and field names. After a concurrent edit, refresh and review the latest revision before reapplying your change.
5. Delete from Details and restore from Recycle bin within 30 days. Reference IDs remain reserved until permanent cleanup. A repeated company and title prompts for confirmation. A repeated reference at that company blocks saving.
6. **Import CSV** provides a template. Check the file first, review warnings, then confirm. An invalid record blocks the whole batch. **Export CSV** downloads every matching non-sample record across pages. Store downloads privately.

## Reading the dashboard

Weekly progress starts Monday in your selected time zone. See the [analytics guide](offers.md) for first-response dates and linked offers. The activity chart switches between seven days and six calendar months. Rates exclude unsubmitted, sample and recycled applications. History counts each qualifying application once per milestone, even after multiple transitions. Interview and HR Discussion count toward interviews. Offer Received, Offer Accepted, Joined and Offer Declined count toward offers. A direct offer can push offers divided by recorded interviews above 100%. Zero denominators display a dash.

Data refreshes after saves, on focus and every 30 seconds while visible with the editor closed. Select Refresh to update manually. Deadlines and follow-ups are display dates. Interview reminders are covered in the [interview guide](interviews.md).

## Browser regression check

Use a disposable local PostgreSQL database and the Spring Boot local profile with the built web client. Install Python Playwright and its Chromium browser, set TEST_MAILBOX to the server user's absolute .careerflow/mail directory, then run **python tests/pipeline_browser.py** from the root. TEST_PORT defaults to 8080. The test creates a fictional user and leaves test data in that disposable environment. It checks registration, verification, onboarding, the board, timeline, recovery, CSV, conversion and page width at 360, 768 and 1366 pixels. Real devices and additional browsers still require validation.
