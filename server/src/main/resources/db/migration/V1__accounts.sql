create table users (
 id uuid primary key, email varchar(254) unique not null, password_hash varchar(100) not null,
 account_state varchar(20) not null default 'ACTIVE', created_at timestamp with time zone default current_timestamp
);
create table profiles (
 user_id uuid primary key references users(id) on delete cascade,
 display_name varchar(80) not null, skills varchar(800) default '', preferred_role varchar(120) default '',
 weekly_goal int default 5 check(weekly_goal>0), timezone varchar(64) default 'Asia/Kolkata',
 currency varchar(3) default 'INR', onboarded boolean default false
);
