\set ON_ERROR_STOP on
\getenv app_password APP_PASSWORD
CREATE ROLE careerflow_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'app_password';
GRANT CONNECT ON DATABASE careerflow TO careerflow_app;
GRANT USAGE, CREATE ON SCHEMA public TO careerflow_app;
