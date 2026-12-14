# Interview preparation

Open **Preparation** in the signed-in menu or choose **Open practice** on the dashboard. Use fictional details in this development pilot. Practice requires no provider key and sends no answers to an external AI service.

## Practice a role

1. In **Technical**, choose a role and topic. The starter bank has 30 prompts spanning Java, Spring Boot, SQL, React, frontend, backend, Python, cloud, DevOps and data analytics. The eight role tracks select relevant topics. **HR** offers eight behavioral prompts common to all tracks.
2. Select a prompt and write an answer. Open **Review guidance** to compare your approach with the suggested reasoning. Use **Practice again** for topics worth revisiting or **Ready** when you can explain the answer confidently.
3. Select **Save answer**. Returning to a prompt restores your latest saved answer and rating. Editing replaces that response. **Reset practice** asks for confirmation and removes the response.
4. **All prompts** includes technical and HR questions. Search the prompt or topic, or filter by New, Practiced, Review or Ready. **Progress** shows distinct questions practiced and marked ready for each topic.

Self-ratings are private study aids. They do not add points to the aptitude score.

## Take a test

Choose **Aptitude** for quantitative reasoning, logical reasoning or data interpretation. Each untimed test has six single-answer questions. Use the arrow keys within a radio group and **Next question** or **Previous** to navigate. Answers stay in the dialog until submission. Leaving or reloading before submission discards unfinished work.

**Submit test** grades the answers on the server. Every correct answer earns one point. An attempt score divides correct answers by questions on that test. The preparation score adds the best earned points on each test and divides by all available aptitude points. Unattempted tests contribute zero. A dash means there are no available points. For example, a first result of 5/6 gives 83.3% for the attempt and 5/18 or 27.8% overall. A subsequent 4/6 on the same test leaves the overall score unchanged.

**Results** keeps each submitted attempt and its explanations. Select **Only missed questions** to focus on errors or **Retake** for a new attempt. These practice results are educational and do not assess hiring prospects.

## Implementation and checks

Flyway migrations V10 and V11 create the schema and populate the bank. Keep published test IDs and answer keys immutable. Add new versions through new migrations. Practice answers and results are included in personal JSON exports and cascade on account deletion.

The REST contract is in [api/contracts.md](../api/contracts.md#preparation). Run the Java tests in server with Maven and run npm test and npm run build in web. The [browser suite](pipeline.md#browser-regression-check) uses a disposable PostgreSQL instance with JOBS_DEMO=true. It verifies role filtering, answer persistence, HR navigation, grading, mistake review, result history and layout widths. AI-generated questions, mock interviews, microphone input and automated STAR feedback are planned separately.
