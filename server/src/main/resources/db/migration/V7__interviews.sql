create table interviews (
 id uuid primary key, user_id uuid not null, application_id uuid not null,
 kind varchar(64) not null, custom_title varchar(120), starts_at timestamp with time zone not null,
 duration int not null check(duration between 1 and 1440),
 state varchar(16) not null check(state in ('Scheduled','Completed','Cancelled')),
 meeting_url varchar(2000), venue varchar(300), result varchar(120), feedback varchar(5000), notes varchar(5000),
 revision int not null default 1, modified_at timestamp with time zone not null default current_timestamp,
 unique(user_id,id), foreign key(user_id,application_id) references applications(user_id,id) on delete cascade,
 unique(user_id,application_id,starts_at,kind)
);
create index round_schedule on interviews(user_id,starts_at);
create table interview_reminders (
 id uuid primary key, user_id uuid not null, interview_id uuid not null,
 lead_minutes int not null check(lead_minutes between 1 and 10080),
 due_at timestamp with time zone not null, read_at timestamp with time zone,
 unique(interview_id,lead_minutes),
 foreign key(user_id,interview_id) references interviews(user_id,id) on delete cascade
);
create index round_reminders on interview_reminders(user_id,read_at,due_at);
