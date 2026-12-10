-- Sprint 10: inspector app (owner's choices, 19 Nov 2026): site visit reports recorded offline on the phone and synced;
-- location recorded with each visit and photo (inspectors only, never public); photos stored like documents
-- (virus-checked, EXIF metadata stripped). Legal basis: DL 9/2022 arts. 37 (fiscalização), 38-39 (vistoria);
-- Law 1/2025 art. 4 (a visit may start a stop order).

-- The id is generated on the phone, so a visit synced twice (lost connection) is stored once.
create table site_visit (
    id                  uuid primary key,
    application_id      uuid references application (id),
    enforcement_case_id uuid references enforcement_case (id),
    parcel_cadastral_id varchar(20)   not null,
    inspector           varchar(64)   not null,     -- opaque Keycloak subject
    visited_at          timestamp with time zone not null,   -- when it happened on site (phone clock)
    received_at         timestamp with time zone not null,   -- when the server got it
    latitude            numeric(9,6),
    longitude           numeric(9,6),
    accuracy_m          integer,
    checklist           text          not null,     -- JSON: item -> OK / NOT_OK / NA
    notes               varchar(4000)
);
create index site_visit_application on site_visit (application_id);
create index site_visit_enforcement on site_visit (enforcement_case_id);

create table visit_photo (
    id           uuid primary key,                  -- generated on the phone (idempotent upload)
    visit_id     uuid          not null references site_visit (id),
    storage_key  varchar(200)  not null,            -- opaque key in the document store
    content_type varchar(40)   not null,
    size_bytes   bigint        not null,
    sha256       varchar(64)   not null,
    taken_at     timestamp with time zone not null,
    latitude     numeric(9,6),
    longitude    numeric(9,6)
);
create index visit_photo_visit on visit_photo (visit_id);
