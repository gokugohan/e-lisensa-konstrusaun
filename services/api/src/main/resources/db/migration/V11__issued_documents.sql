-- Issued official documents are archived once, at issue (DL 9/2022 arts. 26, 27, 43): the licence, the site notice
-- and the use licence. Every download serves these exact bytes; the SHA-256 lets anyone check a copy (public check).
create table issued_document (
    id             uuid primary key,
    application_id uuid         not null references application (id),
    kind           varchar(20)  not null check (kind in ('LICENCE', 'SITE_NOTICE', 'USE_LICENCE')),
    storage_key    varchar(200) not null,   -- opaque: no names or numbers (rule 6)
    sha256         varchar(64)  not null,
    size_bytes     bigint       not null,
    archived_at    timestamp with time zone not null,
    unique (application_id, kind)
);
