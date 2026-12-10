-- Sprint 3: technical designs (DL 9/2022, art. 16) and the licence decision (arts. 20-22).

-- A granted extension lengthens a clock, in the clock's own unit (months for art. 16(1)).
alter table legal_clock add column extension integer not null default 0;

-- Art. 16(1): the 6-month period for technical designs can be extended once. One row per application at most.
create table deadline_extension (
    id              uuid primary key,
    application_id  uuid          not null unique references application (id),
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
