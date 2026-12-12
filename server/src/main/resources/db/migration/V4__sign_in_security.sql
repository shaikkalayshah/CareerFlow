create table factors (
 user_id uuid primary key references users(id) on delete cascade,
 secret varchar(256) not null,
 last_step bigint not null,
 enabled_at timestamp with time zone not null default current_timestamp
);
create table recovery_codes (
 user_id uuid not null references factors(user_id) on delete cascade,
 digest varchar(64) not null,
 primary key(user_id,digest)
);
create table oauth_accounts (
 user_id uuid not null references users(id) on delete cascade,
 provider varchar(16) not null,
 subject varchar(255) not null,
 primary key(provider,subject),
 unique(user_id,provider)
);
alter table sessions add column pending boolean not null default false;
