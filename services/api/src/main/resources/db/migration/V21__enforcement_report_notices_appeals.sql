-- Law 1/2025, read in full (Jornal da República I-11, 12 Mar 2025):
--  art. 4     the stop order is notified in person to the technical director, licence holder, foreman or workers
--  art. 5(1)-(2) the auto de notícia: inspector, offender, WITNESSES, date / TIME / place, reasons, STATE OF THE WORKS
--  art. 5(6)  the property OWNER is also notified (and presumed co-responsible, 5(7))
--  art. 15    complaint, hierarchical appeal, court within 90 days
-- Names of witnesses and of people notified are personal data: staff only, never on the public status, never in the history notes.

alter table enforcement_case
    add column found_at    timestamptz,
    add column witnesses   varchar(1000),
    add column works_state varchar(2000);

create table enforcement_notification (
    id          uuid primary key,
    case_id     uuid         not null references enforcement_case (id),
    party       varchar(20)  not null check (party in ('TECHNICAL_DIRECTOR', 'LICENCE_HOLDER', 'FOREMAN', 'WORKER', 'OWNER')),
    recipient   varchar(200) not null,
    notified_on date         not null,
    how         varchar(20)  not null check (how in ('IN_PERSON', 'POSTED_ON_SITE', 'REGISTERED_MAIL')),
    recorded_by varchar(64)  not null
);
create index enforcement_notification_case on enforcement_notification (case_id);

create table enforcement_appeal (
    id           uuid primary key,
    case_id      uuid          not null references enforcement_case (id),
    kind         varchar(20)   not null check (kind in ('COMPLAINT', 'HIERARCHICAL_APPEAL', 'COURT')),
    against      varchar(200)  not null,           -- what is challenged (free text: the order, a measure, a fine)
    filed_on     date          not null,
    note         varchar(2000),
    outcome      varchar(20)   not null default 'PENDING' check (outcome in ('PENDING', 'ACCEPTED', 'PARTLY_ACCEPTED', 'REJECTED')),
    decided_on   date,
    decision_note varchar(2000),
    recorded_by  varchar(64)   not null,
    decided_by   varchar(64)
);
create index enforcement_appeal_case on enforcement_appeal (case_id);
