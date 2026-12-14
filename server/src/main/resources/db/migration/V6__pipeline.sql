create table resume_versions (
 user_id uuid not null references users(id) on delete cascade,
 label varchar(120) not null,
 created_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,label)
);
alter table applications add column description text;
alter table applications add column required_skills varchar(1500);
alter table applications add column posting_url varchar(2000);
alter table applications add column company_website varchar(2000);
alter table applications add column deadline date;
alter table applications add column work_mode varchar(20);
alter table applications add column employment_type varchar(60);
alter table applications add column experience varchar(200);
alter table applications add column salary_min decimal(15,2);
alter table applications add column salary_max decimal(15,2);
alter table applications add column currency varchar(3);
alter table applications add column recruiter_name varchar(160);
alter table applications add column recruiter_email varchar(254);
alter table applications add column recruiter_phone varchar(40);
alter table applications add column application_source varchar(140);
alter table applications add column resume_version varchar(120);
alter table applications add column priority varchar(16);
alter table applications add column follow_up date;
alter table applications add column rating int;
alter table applications add column tags varchar(500);
alter table applications add constraint application_resume_owner foreign key(user_id,resume_version) references resume_versions(user_id,label);
alter table applications add constraint salary_range check(salary_min>=0 and salary_max>=0 and salary_min<=salary_max);
alter table applications add constraint rating_range check(rating between 1 and 5);
alter table application_history add column changed_fields varchar(1000);
alter table application_history add column previous_status varchar(32);
create index pipeline_status on applications(user_id,status,submitted_on);
create index pipeline_reference on applications(user_id,reference_code);
create index pipeline_due on applications(user_id,deadline,follow_up);
create index pipeline_history on application_history(user_id,changed_at);
create index pipeline_purge on applications(deleted_at);
create table import_receipts(
 user_id uuid not null references users(id) on delete cascade,
 request_id uuid not null,
 digest varchar(64) not null,
 imported int not null,
 created_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,request_id)
);
