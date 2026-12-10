-- System administration (ADR 0028): who changed users, roles or the holiday calendar, when and why.
-- Accounts themselves live in Keycloak; e-Lisensa keeps only this trail (no passwords, ever).
create table admin_event (
    id            uuid primary key,
    at            timestamp with time zone not null,
    actor_subject varchar(64)   not null,   -- opaque Keycloak subject of the administrator
    actor_name    varchar(120)  not null,   -- their username, for the audit log (staff-only screen)
    action        varchar(40)   not null,   -- e.g. USER_CREATED, ROLES_CHANGED, HOLIDAY_ADDED
    target        varchar(200)  not null,   -- username or holiday date
    detail        varchar(2000)
);
create index admin_event_at on admin_event (at desc);
