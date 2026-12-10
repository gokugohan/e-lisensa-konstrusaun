-- Sprint 2: external consultations (DL 9/2022, art. 15) and per-body clocks.

-- A legal clock normally belongs to the case itself (subject is null: at most one running).
-- A consultation clock runs beside it, one per consulted body (subject = body code), art. 15(3): 30 working days.
alter table legal_clock add column subject varchar(40);

create table consultation (
    id               uuid primary key,
    application_id   uuid        not null references application (id),
    body             varchar(40) not null,
    sent_on          date        not null,
    answered_on      date,
    result           varchar(20),            -- FAVOURABLE | CONDITIONAL | UNFAVOURABLE
    note             varchar(2000),
    answered_by      varchar(64),            -- opaque Keycloak subject of the body's officer
    version          bigint      not null default 0,
    constraint consultation_one_per_body unique (application_id, body)
);
create index consultation_body_idx on consultation (body, answered_on);
