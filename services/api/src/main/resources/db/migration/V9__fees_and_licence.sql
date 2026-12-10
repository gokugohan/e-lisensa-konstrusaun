-- Sprint 5a: fees and guarantee (DL 9/2022 arts. 24, 29), payment, licence issue (art. 26), lapse (art. 30).

-- Licence number, given when MOP issues the licence document (art. 26).
create sequence licence_number_seq;
alter table application
    add column licence_number    varchar(30) unique,
    add column licence_issued_on date;

-- The fee notice is frozen when the licence is approved: a later change of the (still illustrative) fee table
-- does not change what this applicant was asked to pay.
create table fee_notice (
    application_id    uuid          primary key references application (id),
    payment_reference varchar(40)   not null unique,
    total_usd         numeric(12,2) not null,
    guarantee_usd     numeric(12,2) not null,   -- art. 24: 5% of the cost of works above US$100,000
    illustrative      boolean       not null,   -- true until MOP approves the fee schedule (art. 29)
    issued_on         date          not null,
    declared_on       date,                     -- applicant says it is paid (receipt uploaded)
    confirmed_on      date,                     -- MOP checked the receipt
    confirmed_by      varchar(64),
    rejected_note     varchar(2000),
    version           bigint        not null default 0
);

create table fee_item (
    application_id uuid          not null references fee_notice (application_id),
    item           varchar(40)   not null,
    amount_usd     numeric(12,2) not null,
    primary key (application_id, item)
);
