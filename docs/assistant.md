# Career assistant pilot

Sign in and open **Career assistant** in the workspace. This feature is separate from the public demo. It runs on the CareerFlow server with deterministic rules, a small technology vocabulary and editable templates. No model, API key, speech service or outside provider is involved. Use fictional data during testing.

## Try a session

1. Choose **Four-week roadmap**, type Java or another skill and select **Get guidance**. For a targeted plan, select an application. Its role takes precedence over the profile role. If explicit skills are unavailable, the service checks the description for known technologies.
2. For **Skill gaps & resources**, select a profile or text-based resume and the target application. Confirm access for this request. The selected resume takes precedence over profile skills. Keyword absence is only a prompt for review. A scanned PDF may lack readable text.
3. For **Weekly progress insight**, enable application metrics. The service compares submissions to your weekly goal. Use Analytics for detailed conversion rates.
4. Review resume headings, long sentences and repeated words. For summaries, bullets, cover letters and messages, replace every placeholder with your own facts. Copying uses the browser clipboard. No message is sent.
5. Start a three-question text or voice mock. Voice requires browser permission and HTTPS or localhost. Record up to two minutes per take, stop and replay locally. Changing questions or leaving the page discards the audio. Type the answer for feedback. Four word-pattern checks look for situation, task, action and result. They cannot judge accuracy, tone, delivery or employer suitability.
6. Open a recent request to resume an unfinished interview. Each question accepts one written answer. Requests are independent. The assistant does not infer context from previous chats.

## Data and limits

CareerFlow stores prompts, replies, question sets, answer feedback and selected context categories for up to 90 days. Replies may contain details from selected records. History is included in the private account export. Clear history deletes all turns immediately. The daily usage ledger remains. Expired content is hidden on read and swept hourly while the server is running. Usage keys are swept after 91 days.

The server applies daily limits using the profile time zone. ASSISTANT_TEXT_LIMIT defaults to 20 and ASSISTANT_VOICE_LIMIT defaults to 3. Set lower nonnegative integers and restart to reduce capacity. A voice start uses one voice session. A text start, written answer or other guidance request uses one text request. A retry with the same key and payload returns the original unexpired response. Clearing history never restores a quota.

## Verification and release limits

Apply Flyway V13 through Spring Boot. Run Maven verify in server and npm test followed by npm run build in web. The verification workflow also runs tests/pipeline_browser.py against PostgreSQL and uses a synthetic microphone in Chromium. Physical microphones, Safari, Android and iOS require separate checks before production.

External generative AI, autonomous daily AI insights, conversation memory across requests, transcription and semantic grading remain outside this fallback. Enabling provider-backed processing requires provider and budget review, a data preview and separate explicit consent. No flag here enables external sharing.
