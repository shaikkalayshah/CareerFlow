# Interview scheduling

Sign in to the local workspace and add an application. Choose **Interviews → Schedule interview** and search for the saved role. Check your profile time zone first. Choose the interview type, start, duration and optional HTTPS meeting link or venue. The server rejects local times that are skipped or repeated during daylight saving transitions.

Select a date to filter the month. **Upcoming** lists the next ten scheduled rounds. **Past** includes earlier starts and completed or cancelled rounds in the chosen month. Use **All rounds** to see a single application's history across months. Choose **Add round** to schedule the next stage without re-entering the company. Open a round by its title to reschedule, cancel, save results and feedback or delete it permanently.

Each round change adds an application timeline entry. The application stage remains under your control. Completed rounds count toward interview conversion for submitted applications. Several rounds on one application count once. Recycling an application hides its rounds and alerts. Restoring it within 30 days brings them back.

## Alerts and calendars

In-app alerts default to 1440 and 60 minutes before the start. Enter up to five different lead times between 1 and 10080 minutes or clear the field to disable alerts. Already due alerts appear on the next workspace refresh and expire at the start. Dismissals persist across edits. Rescheduling resets them. The visible workspace refreshes approximately every 30 seconds. This pilot has no background push or email delivery.

**Download ICS** exports the saved event in UTC with the company, role, type, venue and meeting link. Treat the file as private. **Add to Google Calendar** asks permission to share those details and opens a draft for review. Neither option includes results, feedback or notes. Subsequent changes require a manual calendar update. Two-way Google sync and OAuth calendar access are outside this pilot.

## Implementation and tests

The V7 migration runs on startup. Interviews.java applies owner checks, local time validation and revision preconditions. RoundCalendar.java generates iCalendar text. The React calendar and dialog live in web/src/Interviews.jsx and web/src/RoundEditor.jsx. Use the [tracker testing instructions](pipeline.md#browser-regression-check) to exercise scheduling, reminders, export and feedback with disposable data. No additional credentials are required.
