create table resume_series (
 user_id uuid not null references users(id) on delete cascade,
 collection_name varchar(80) not null,
 last_version int not null check(last_version>0),
 primary key(user_id,collection_name)
);
create table resume_files (
 id uuid primary key,
 user_id uuid not null,
 label varchar(120) not null,
 collection_name varchar(80) not null,
 version_number int not null check(version_number>0),
 created_at timestamp with time zone not null default current_timestamp,
 file_size int not null check(file_size between 1 and 5242880),
 pages int not null check(pages between 1 and 20),
 pdf_bytes bytea not null,
 extracted_text text not null,
 foreign key(user_id,label) references resume_versions(user_id,label) on delete cascade,
 foreign key(user_id,collection_name) references resume_series(user_id,collection_name) on delete cascade,
 unique(user_id,collection_name,version_number),
 unique(user_id,label)
);
create index resume_chronology on resume_files(user_id,created_at);
