-- A notice to a role's shared inbox (e.g. all MOP technicians) is read per person: one technician reading it no
-- longer marks it read for the others. Personal notices keep using notification.read_at.
create table notification_read (
    notification_id uuid        not null references notification (id),
    subject         varchar(64) not null,   -- opaque Keycloak subject
    read_at         timestamp with time zone not null,
    primary key (notification_id, subject)
);
