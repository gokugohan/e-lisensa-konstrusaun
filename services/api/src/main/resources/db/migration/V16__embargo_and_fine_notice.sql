-- Sprint 9b: a stop order on licensed works (Law 1/2025 art. 4) and the fine notice (DL 9/2022 art. 46).

-- While a stop order holds, the licence case carries it: works actions are refused and the public check says so.
-- The licensing workflow's own status is not touched (it resumes where it was when the order lapses or the case closes).
alter table application
    add column embargo_reference varchar(20),
    add column embargoed_on      date;

-- Payment reference printed on the fine notice (paid at the bank or Treasury, MOP confirms; same channel as the fees).
alter table fine add column payment_reference varchar(40);
update fine set payment_reference = 'MOP-' || upper(substr(replace(id::text, '-', ''), 1, 12)) where payment_reference is null;
alter table fine alter column payment_reference set not null;
alter table fine add constraint fine_payment_reference_unique unique (payment_reference);
