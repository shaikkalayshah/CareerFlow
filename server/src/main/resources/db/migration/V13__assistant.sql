create table assistant_usage (
 user_id uuid not null references users(id) on delete cascade,
 request_key uuid not null,local_day date not null,
 kind varchar(8) not null check(kind in ('text','voice')),
 created_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,request_key)
);
create index assistant_daily on assistant_usage(user_id,local_day,kind);
create table assistant_turns (
 user_id uuid not null,request_key uuid not null,
 task varchar(24) not null,prompt text not null,reply text not null,
 questions text,context_label varchar(600) not null,
 parent_id uuid,position_no int check(position_no between 1 and 3),
 digest varchar(100) not null,
 created_at timestamp with time zone not null,expires_at timestamp with time zone not null,
 primary key(user_id,request_key),
 foreign key(user_id,request_key) references assistant_usage(user_id,request_key) on delete cascade,
 foreign key(user_id,parent_id) references assistant_turns(user_id,request_key) on delete cascade,
 unique(user_id,parent_id,position_no),
 check((parent_id is null and position_no is null) or (parent_id is not null and position_no is not null))
);
create index assistant_recent on assistant_turns(user_id,created_at);
create index assistant_expired on assistant_turns(expires_at);
