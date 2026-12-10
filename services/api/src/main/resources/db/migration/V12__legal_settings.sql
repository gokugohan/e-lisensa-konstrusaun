-- Legal settings (owner's request, 19 Nov 2026): the open legal questions for MOP become settings a legal administrator
-- can change without a new release. Each change is a new numbered version holding ALL settings (a snapshot), with who
-- changed it, when and why. A case keeps the version in force when it was submitted (like the fee notice, V9).
create table rule_set (
    version     integer primary key,
    settings    text          not null,   -- JSON, see tl.elisensa.rules.RuleSet
    note        varchar(2000) not null,   -- why (e.g. "MOP letter of ..., question 7")
    changed_by  varchar(64)   not null,   -- opaque Keycloak subject; "system" for the first version
    changed_at  timestamp with time zone not null
);

-- Version 1 = what the system did before settings existed (no behaviour changes on upgrade).
insert into rule_set (version, settings, note, changed_by, changed_at) values (1,
 '{"consultedBodies":["ANLA","FIRE","EDTL","BTL","CIVIL_PROTECTION"],"opinionsBeforeDecision":"NONE_BLOCK","bindingBodies":[],"extensionGrantedBy":"TECHNICIAN","extensionMaxMonths":6,"licenceClockFrom":"TECHNICAL_DESIGNS","siteNoticeHolder":"INITIALS","defaultWorksMonths":12,"maxWorksMonths":120,"lapseDeclaredBy":"TECHNICIAN","inspectionCommittee":""}',
 'Initial settings: the behaviour before legal settings existed (ADR 0016).', 'system', now());

alter table application add column rules_version integer references rule_set (version);
