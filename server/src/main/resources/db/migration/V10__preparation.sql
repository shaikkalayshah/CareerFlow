create table practice_questions (
 id int primary key, category varchar(16) not null check(category in ('Technical','HR')),
 topic varchar(64) not null, difficulty varchar(24) not null, prompt text not null, guidance text not null
);
create table practice_tracks (
 track varchar(80) not null,topic varchar(64) not null,primary key(track,topic)
);
create table practice_reviews (
 user_id uuid not null references users(id) on delete cascade,
 question_id int not null references practice_questions(id),
 response varchar(5000) not null, state varchar(16) not null check(state in ('Review','Ready')),
 updated_at timestamp with time zone not null default current_timestamp,
 primary key(user_id,question_id)
);
create table aptitude_tests (
 id varchar(32) primary key,title varchar(100) not null
);
create table aptitude_items (
 test_id varchar(32) not null references aptitude_tests(id),position_no int not null,
 prompt text not null,choice_a varchar(240) not null,choice_b varchar(240) not null,
 choice_c varchar(240) not null,choice_d varchar(240) not null,
 solution int not null check(solution between 0 and 3),explanation text not null,
 primary key(test_id,position_no)
);
create table test_attempts (
 id uuid primary key,user_id uuid not null references users(id) on delete cascade,
 test_id varchar(32) not null references aptitude_tests(id),request_key uuid not null,
 earned int not null,possible int not null check(possible>0),check(earned between 0 and possible),
 submitted_at timestamp with time zone not null default current_timestamp,
 unique(user_id,request_key),unique(user_id,id,test_id)
);
create index prep_history on test_attempts(user_id,submitted_at);
create index prep_best on test_attempts(user_id,test_id,earned);
create table attempt_answers (
 user_id uuid not null,attempt_id uuid not null,test_id varchar(32) not null,position_no int not null,
 chosen int not null check(chosen between 0 and 3),
 primary key(attempt_id,position_no),
 foreign key(user_id,attempt_id,test_id) references test_attempts(user_id,id,test_id) on delete cascade,
 foreign key(test_id,position_no) references aptitude_items(test_id,position_no)
);
