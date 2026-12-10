-- A wrong upload can be removed by the applicant while its stage is open (then uploaded again = replaced).
-- The row stays (who removed it, when) for the audit trail; lists, checklists and downloads ignore it.
alter table document
    add column removed_on timestamp with time zone,
    add column removed_by varchar(64);
