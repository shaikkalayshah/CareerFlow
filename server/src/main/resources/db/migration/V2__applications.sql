create table applications (
 id uuid primary key, user_id uuid not null references users(id) on delete cascade,
 company varchar(160) not null, title varchar(180) not null, status varchar(32) not null,
 reference_code varchar(120), submitted_on date, location varchar(160), notes varchar(5000),
 revision int not null default 1, modified_at timestamp with time zone default current_timestamp,
 deleted_at timestamp with time zone, unique(user_id,company,reference_code), unique(user_id,id)
);
create index applications_list on applications(user_id,deleted_at,modified_at);
create table application_history(
 user_id uuid not null, application_id uuid not null, revision int not null,
 status varchar(32) not null, event varchar(24) not null,
 changed_at timestamp with time zone default current_timestamp,
 primary key(application_id,revision),
 foreign key (user_id,application_id) references applications(user_id,id) on delete cascade
);
