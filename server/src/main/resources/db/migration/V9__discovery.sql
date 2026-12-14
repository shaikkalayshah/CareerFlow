create table job_listings (
 id varchar(80) primary key, source varchar(24) not null, company varchar(200) not null,
 title varchar(240) not null, location varchar(600) not null, employment_type varchar(120) not null,
 experience_level varchar(120) not null, description text not null, skills varchar(1500) not null,
 url varchar(2000) unique, salary_min decimal(15,2), salary_max decimal(15,2), currency varchar(3),
 published_at timestamp with time zone not null, expires_at timestamp with time zone,
 refreshed_at timestamp with time zone not null, valid_until timestamp with time zone not null
);
create index job_fresh on job_listings(source,valid_until,published_at);
create table saved_jobs (
 user_id uuid not null references users(id) on delete cascade,
 job_id varchar(80) not null references job_listings(id),
 saved_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,job_id)
);
create index saved_listing on saved_jobs(job_id);
create table job_reports (
 user_id uuid not null references users(id) on delete cascade,
 job_id varchar(80) not null references job_listings(id),
 category varchar(60) not null, state varchar(16) not null default 'Open',
 reported_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,job_id)
);
create index report_listing on job_reports(job_id);
create table job_preferences (
 user_id uuid primary key references users(id) on delete cascade,
 experience_level varchar(40) not null, alerts boolean not null default false,
 threshold int not null check(threshold between 0 and 100), dismissed_on date
);
