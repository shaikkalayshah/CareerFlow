alter table users add column verified_at timestamp with time zone;
alter table users alter column account_state set default 'PENDING';
update users set account_state='PENDING' where account_state='ACTIVE';
create table verification_tokens(
 user_id uuid not null references users(id) on delete cascade,
 purpose varchar(12) not null check (purpose in ('VERIFY','RESET')),
 digest varchar(64) not null unique,
 issued_at timestamp with time zone not null,
 expires_at timestamp with time zone not null,
 primary key(user_id,purpose)
);
create index verification_expiry on verification_tokens(expires_at);
create table sessions(
 id uuid primary key,
 user_id uuid not null references users(id) on delete cascade,
 digest varchar(64) not null unique,
 started_at timestamp with time zone not null,
 expires_at timestamp with time zone not null
);
create index session_owner on sessions(user_id,expires_at);
