-- Sprint 1: every application belongs to the Keycloak subject (opaque id, not a name or number)
-- that created it. Applicants see only their own; MOP staff see all (server-enforced).
-- Nullable only for rows created before login existed (Sprint 0 demo data).
alter table application add column owner_subject varchar(64);
create index application_owner_idx on application (owner_subject);
