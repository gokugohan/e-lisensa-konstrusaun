-- Sprint 4b: the plot and applicant facts that decide eligibility (DL 9/2022 arts. 4, 6, 7, 11) and the required
-- documents (arts. 10(2), 12, 17) are kept with the application, so both are computed by the server from one source.
-- Defaults only fill rows created before this migration (demo data).
alter table application
    add column urban              boolean not null default true,
    add column risk_zone          boolean not null default false,
    add column external_infra     boolean not null default false,
    add column env_risk           boolean not null default false,
    add column owner_is_applicant boolean not null default true,   -- false: owner's authorisation needed (art. 10(2))
    add column land_titled        boolean not null default true;   -- false: cadastral survey declaration (Law 13/2017)
