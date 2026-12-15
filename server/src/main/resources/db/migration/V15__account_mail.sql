-- Serialize daily reservations across instances. No recipient addresses or codes in the ledger.
create table account_mail_budget(id integer primary key check (id=1));
insert into account_mail_budget values(1);
create table account_mail_usage(
 id uuid primary key, user_id uuid references users(id) on delete set null,
 reserved_at timestamp with time zone not null,
 state varchar(12) not null check (state in ('queued','accepted','failed','obsolete'))
);
create index account_mail_window on account_mail_usage(reserved_at,user_id);
