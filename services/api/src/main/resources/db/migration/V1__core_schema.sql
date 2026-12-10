-- e-Lisensa core schema (Flowable manages its own ACT_/FLW_ tables).

create sequence application_reference_seq start with 1;

create table application (
    id                  uuid primary key,
    reference           varchar(20)  not null unique,
    applicant_name      varchar(200) not null,
    applicant_id_number varchar(40)  not null,
    parcel_cadastral_id varchar(20)  not null,
    work_type           varchar(20)  not null,
    building_use        varchar(20)  not null,
    floors              integer      not null check (floors >= 1),
    gross_area_m2       numeric(10,2) not null check (gross_area_m2 > 0),
    cost_usd            numeric(14,2) not null check (cost_usd >= 0),
    description         varchar(2000),
    regime              varchar(20),
    status              varchar(30)  not null,
    created_on          date         not null,
    submitted_on        date,
    process_instance_id varchar(64),
    version             bigint       not null default 0
);
create index application_status_idx on application (status);
create index application_applicant_idx on application (applicant_id_number);

create table legal_clock (
    id                  uuid primary key,
    application_id      uuid        not null references application (id),
    kind                varchar(40) not null,
    started_on          date        not null,
    paused_on           date,
    paused_working_days integer     not null default 0,
    stopped_on          date
);
create index legal_clock_running_idx on legal_clock (application_id) where stopped_on is null;

-- Append-only: no update or delete from the application role (grant only insert/select in production).
create table audit_event (
    id             uuid primary key,
    seq            bigint generated always as identity,
    application_id uuid         not null references application (id),
    at             timestamptz  not null,
    actor          varchar(20)  not null,
    event_key      varchar(60)  not null,
    note           varchar(2000),
    article        varchar(60)
);
create index audit_event_application_idx on audit_event (application_id, at);

create table holiday (
    day       date primary key,
    name      varchar(120) not null,
    estimated boolean      not null default false
);
