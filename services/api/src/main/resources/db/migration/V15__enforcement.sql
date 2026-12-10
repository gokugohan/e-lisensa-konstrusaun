-- Sprint 9: enforcement (Law 1/2025) and fines (DL 9/2022 art. 46). Owner's choices, 19 Nov 2026: stop order to
-- decision plus fines; a new head-of-service role confirms; notice PDF + public status page; CMMN engine.

create sequence enforcement_reference_seq;

-- One enforcement case per finding on a plot. The works may have no licence (no application), so the case stands on
-- its own; it links to a licence case when there is one, and later to the legalisation application (art. 13).
create table enforcement_case (
    id                     uuid primary key,
    reference              varchar(20)   not null unique,      -- EMB-yyyy-nnnn, public (status page, QR)
    parcel_cadastral_id    varchar(20)   not null,
    location               varchar(300)  not null,             -- where the works are (no owner names)
    finding                varchar(40)   not null,
    description            varchar(2000) not null,
    application_id         uuid references application (id),   -- the licence case, if the works have one
    status                 varchar(20)   not null,
    stop_order_on          date          not null,
    issued_by              varchar(64)   not null,             -- opaque Keycloak subjects, here and below
    confirm_due_on         date          not null,             -- art. 5(3): 7 working days, or the order lapses
    confirmed_on           date,
    confirmed_by           varchar(64),
    decision_due_on        date,                               -- art. 7: 3 months after confirmation
    decision               varchar(20) check (decision in ('LEGALISE', 'CORRECT', 'DEMOLISH')),
    decision_note          varchar(2000),
    decision_deadline      date,                               -- by when the offender must legalise / correct / demolish
    decided_on             date,
    decided_by             varchar(64),
    legalisation_application_id uuid references application (id),
    closed_on              date,
    closed_note            varchar(2000),
    case_instance_id       varchar(64),                        -- Flowable CMMN case
    version                bigint        not null default 0
);
create index enforcement_case_status on enforcement_case (status);

-- The case's history: who did what, when, why, under which article (same idea as audit_event).
create table enforcement_event (
    id             uuid primary key,
    case_id        uuid          not null references enforcement_case (id),
    at             timestamp with time zone not null,
    actor          varchar(20)   not null,   -- role word shown to users
    actor_subject  varchar(64),              -- opaque subject, never shown
    event_key      varchar(60)   not null,
    note           varchar(2000),
    article        varchar(60)
);
create index enforcement_event_case on enforcement_event (case_id, at);

-- DL 9/2022 art. 46: fines, within the legal range of the offence (frozen on the fine). Paid at the bank or Treasury;
-- MOP confirms. Contested fines go to court (art. 46(14)): recorded, not decided here.
create table fine (
    id             uuid primary key,
    case_id        uuid          not null references enforcement_case (id),
    offence        varchar(40)   not null,
    company        boolean       not null,
    min_usd        numeric(12,2) not null,
    max_usd        numeric(12,2) not null,
    amount_usd     numeric(12,2) not null check (amount_usd between min_usd and max_usd),
    offender_name  varchar(200)  not null,   -- needed to collect; never public, never in notices or logs
    reasons        varchar(2000) not null,
    issued_on      date          not null,
    issued_by      varchar(64)   not null,
    status         varchar(20)   not null check (status in ('ISSUED', 'PAID', 'CONTESTED')),
    paid_on        date,
    confirmed_by   varchar(64),
    version        bigint        not null default 0
);

-- Question 17 (art. 7): who decides the measure. Added to every stored settings version: the Director-General.
update rule_set set settings = (settings::jsonb || '{"enforcementDecidedBy":"DIRECTOR"}'::jsonb)::text;
