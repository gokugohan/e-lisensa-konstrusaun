-- Sprint 8: works-period extension (DL 9/2022 art. 30) and deadline notifications (owner's choices, 19 Nov 2026).

-- Art. 30: one extension of the works period, at most half of it. Who grants it is a legal setting (question 15).
create table works_extension (
    application_id  uuid          primary key references application (id),
    reason          varchar(2000) not null,
    requested_on    date          not null,
    requested_by    varchar(64)   not null,   -- opaque Keycloak subject
    decided_on      date,
    granted         boolean,
    granted_months  integer,
    note            varchar(2000),
    decided_by      varchar(64),
    version         bigint        not null default 0
);

-- Question 15 added to every stored settings version with the behaviour so far (no extension existed; the
-- technician is the default decider, as for question 5).
update rule_set set settings = (settings::jsonb || '{"worksExtensionGrantedBy":"TECHNICIAN"}'::jsonb)::text;

-- In-app notifications, and the outbox for SMS / email senders to come (no sender configured yet: rows stay PENDING).
-- A notice goes to one person (subject) or to a role's shared inbox (e.g. mop-technician). Texts are translation
-- keys + parameters (case reference, clock kind, dates): no names or other personal data (rule 6).
create table notification (
    id                uuid primary key,
    recipient_subject varchar(64),
    recipient_role    varchar(40),
    application_id    uuid references application (id),
    message_key       varchar(60)  not null,
    params            text         not null,   -- JSON object of strings
    created_at        timestamp with time zone not null,
    read_at           timestamp with time zone,
    external_status   varchar(20)  not null default 'PENDING' check (external_status in ('PENDING', 'SENT', 'FAILED')),
    dedupe_key        varchar(160) not null unique,  -- one notice per clock and level (75%, 90%, overdue)
    check (recipient_subject is not null or recipient_role is not null)
);
create index notification_subject on notification (recipient_subject, created_at desc);
create index notification_role on notification (recipient_role, created_at desc);
