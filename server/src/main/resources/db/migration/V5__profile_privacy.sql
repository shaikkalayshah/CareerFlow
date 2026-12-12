alter table profiles add column phone varchar(32);
alter table profiles add column location varchar(160);
alter table profiles add column education varchar(1500);
alter table profiles add column qualifications varchar(1500);
alter table profiles add column experience varchar(3000);
alter table profiles add column preferred_locations varchar(600);
alter table profiles add column expected_salary decimal(15,2) check(expected_salary>=0);
alter table profiles add column employment_status varchar(80);
alter table profiles add column github varchar(500);
alter table profiles add column linkedin varchar(500);
alter table profiles add column portfolio varchar(500);
alter table profiles add column photo text;
alter table profiles add column theme varchar(6) not null default 'system' check(theme in ('light','dark','system'));
alter table sessions add column remembered boolean not null default false;
alter table applications add column sample boolean not null default false;
create table login_devices (
 user_id uuid not null references users(id) on delete cascade,
 fingerprint varchar(64) not null,
 last_seen timestamp with time zone not null,
 primary key(user_id,fingerprint)
);
create table login_alerts (
 id uuid primary key,
 user_id uuid not null references users(id) on delete cascade,
 created_at timestamp with time zone not null default current_timestamp,
 read_at timestamp with time zone
);
create index login_alerts_owner on login_alerts(user_id,created_at);
