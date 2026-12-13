# Intermediate MVP
Approved stack: Java 21, Spring Boot, JDBC, MySQL 8, React, Bootstrap, Maven.
Existing main is preserved. Existing PostgreSQL migrations and account flows are not MySQL compatible until audited. New isolated foundation lives in mvp/; do not deploy the old server against the new schema.
Priority: authentication and ownership, application tracker with transactional history, interviews, reminders, analytics. Resume and question bank follow if time permits.
Design: indigo, light/dark, hybrid dashboard, table and Kanban, desktop sidebar and mobile navigation.
Release gate: build, MySQL integration tests, CSRF and ownership tests, responsive checks. Test data only until security verified.
