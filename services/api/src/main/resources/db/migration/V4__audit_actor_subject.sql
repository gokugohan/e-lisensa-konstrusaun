-- Accountability: which logged-in user (opaque Keycloak subject) acted. Null for system and timer events.
-- Never shown in the case timeline or the public register; for the audit trail only.
alter table audit_event add column actor_subject varchar(64);
