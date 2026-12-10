-- Sprint 4: documents of an application (DL 9/2022 arts. 10(2), 12, 17). The file itself is in S3 storage
-- (MinIO) under an opaque key; only files that passed the virus scan are ever stored.
create table document (
    id             uuid primary key,
    application_id uuid          not null references application (id),
    kind           varchar(40)   not null,   -- configured document type, e.g. prelimDrawings
    stage          smallint      not null,   -- 1 = application, 2 = technical designs
    file_name      varchar(200)  not null,   -- as uploaded, path stripped; never used in URLs or logs
    content_type   varchar(100)  not null,   -- from the file's own bytes, not the browser's claim
    size_bytes     bigint        not null,
    sha256         varchar(64)   not null,
    object_key     varchar(100)  not null unique,
    uploaded_on    timestamptz   not null,
    uploaded_by    varchar(64)   not null    -- opaque Keycloak subject
);
create index document_application_idx on document (application_id, kind);
