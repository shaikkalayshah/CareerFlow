alter table applications add column first_response_on date;
alter table applications add constraint response_after_submission check(first_response_on is null or
 (submitted_on is not null and first_response_on>=submitted_on));

create table job_offers (
 id uuid primary key,user_id uuid not null references users(id) on delete cascade,
 company varchar(160) not null,title varchar(180) not null,currency varchar(3) not null check(currency in ('INR','USD','EUR','GBP')),
 ctc decimal(15,2) not null check(ctc>0),base_salary decimal(15,2) not null check(base_salary>=0 and base_salary<=ctc),
 bonus decimal(15,2) check(bonus>=0),deductions decimal(15,2) check(deductions>=0 and deductions<=base_salary),
 benefits varchar(3000),location varchar(160),relocation varchar(1000),work_mode varchar(20) not null,
 deadline date,revision int not null default 1,created_at timestamp with time zone not null default current_timestamp,
 modified_at timestamp with time zone not null default current_timestamp,unique(user_id,id)
);
create index offer_deadlines on job_offers(user_id,deadline,id);
create table offer_links (
 user_id uuid not null,offer_id uuid primary key,application_id uuid not null,
 foreign key(user_id,offer_id) references job_offers(user_id,id) on delete cascade,
 foreign key(user_id,application_id) references applications(user_id,id) on delete cascade
);
create index linked_application on offer_links(user_id,application_id);
create table offer_ratings (
 user_id uuid not null,offer_id uuid not null,criterion varchar(24) not null,rating int not null check(rating between 1 and 5),
 primary key(offer_id,criterion),foreign key(user_id,offer_id) references job_offers(user_id,id) on delete cascade
);
create table comparison_weights (
 user_id uuid not null references users(id) on delete cascade,criterion varchar(24) not null,
 importance int not null check(importance between 0 and 100),primary key(user_id,criterion)
);
create view application_outcomes as
 select a.id,a.user_id,a.company,a.submitted_on,a.first_response_on,a.application_source,a.resume_version,a.required_skills,a.status,
 case when a.status not in ('Saved','Joined','Rejected','Withdrawn','Offer Declined','No Response') then 1 else 0 end as active,
 case when exists(select 1 from application_history h where h.user_id=a.user_id and h.application_id=a.id and h.status in ('Interview','HR Discussion'))
  or exists(select 1 from interviews i where i.user_id=a.user_id and i.application_id=a.id and i.state='Completed') then 1 else 0 end as interviewed,
 case when exists(select 1 from application_history h where h.user_id=a.user_id and h.application_id=a.id and h.status in ('Offer Received','Offer Accepted','Joined','Offer Declined'))
  or exists(select 1 from offer_links l where l.user_id=a.user_id and l.application_id=a.id) then 1 else 0 end as offered,
 case when exists(select 1 from application_history h where h.user_id=a.user_id and h.application_id=a.id and h.status='Shortlisted') then 1 else 0 end as shortlisted,
 case when a.status='Rejected' then 1 else 0 end as rejected,
 case when exists(select 1 from application_history h where h.user_id=a.user_id and h.application_id=a.id and h.status in ('Offer Accepted','Joined')) then 1 else 0 end as selected
 from applications a where a.submitted_on is not null and a.sample=false and a.deleted_at is null;
