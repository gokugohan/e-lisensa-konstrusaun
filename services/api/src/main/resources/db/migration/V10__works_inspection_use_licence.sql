-- Sprint 6: works (DL 9/2022 arts. 25, 28, 30), final inspection (arts. 38-39), use licence (art. 43).

-- Works period stated by the applicant (months; owner's choice 19 Nov 2026), changeable by the technician's proposal
-- and printed on the licence (art. 25). Null for cases created before Sprint 6: the configured default applies.
alter table application
    add column works_months          integer check (works_months between 1 and 120),
    add column works_started_on      date,    -- art. 30: start within 90 working days of issue
    add column works_stopped_on      date,    -- set while works are stopped; art. 30: more than 30 days = lapse
    add column use_licence_number    varchar(30) unique,
    add column use_licence_issued_on date;

create sequence use_licence_number_seq;

-- A case clock whose limit is set per case (the works period) instead of by the law's fixed number.
alter table legal_clock add column custom_limit integer;

-- Final inspection (vistoria). A new row each time the holder asks again after corrections.
create table inspection (
    id             uuid primary key,
    application_id uuid          not null references application (id),
    requested_on   date          not null,
    scheduled_for  date,                      -- art. 38: the committee is notified at least 15 working days ahead
    committee      varchar(500),              -- who inspects (officials, by role and name); open question for MOP
    scheduled_by   varchar(64),               -- opaque Keycloak subject
    result         varchar(20)   check (result in ('APPROVED', 'CORRECTIONS')),
    note           varchar(2000),
    decided_on     date,
    decided_by     varchar(64),
    version        bigint        not null default 0
);
create index inspection_application on inspection (application_id);
