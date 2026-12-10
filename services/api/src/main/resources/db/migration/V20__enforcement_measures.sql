-- Law 1/2025, read in full (Jornal da República I-11, 12 Mar 2025): the measures after a stop order.
--  art. 5(5)  the top official may refuse to confirm the stop order, with reasons: it ends at once
--  art. 6(3)  on disobedience: seal the site and / or seize materials and equipment
--  arts. 8-10 coercive demolition with administrative possession; costs charged, unpaid after 20 days -> collected in court
--  art. 11    administrative eviction: effective on notice, carried out within 30 days (at once if imminent risk)
--  art. 12    cessation of use: effective 10 days after notice; utilities may be cut, the space sealed
--  art. 13(4) transitional stay of up to 5 years (own home or small essential business, four conditions)
--  art. 16    not obeying a measure is a crime of disobedience (recorded; for the Public Prosecutor)

alter table enforcement_case
    add column not_confirmed_note varchar(2000);

create table enforcement_measure (
    id             uuid primary key,
    case_id        uuid          not null references enforcement_case (id),
    kind           varchar(30)   not null check (kind in
                       ('SITE_SEALING', 'COERCIVE_DEMOLITION', 'EVICTION', 'CESSATION_OF_USE', 'TRANSITIONAL_STAY')),
    ordered_on     date          not null,
    effective_on   date          not null,   -- art. 11(2): on notice; art. 12(2): 10 days after notice
    due_on         date,                     -- art. 11(3): eviction within 30 days; art. 13(4): end of the stay
    reasons        varchar(2000) not null,
    options        varchar(200),             -- e.g. CUT_UTILITIES,SEAL_SPACE (art. 12(3)); IMMINENT_RISK (art. 11(3))
    costs_usd      numeric(12,2),            -- art. 10(1): costs of the coercive demolition
    costs_due_on   date,                     -- art. 10(2): 20 days after notice, then collected in court
    ordered_by     varchar(64)   not null
);
create index enforcement_measure_case on enforcement_measure (case_id);

-- Whether Law 1/2025's day counts (7, 10, 20, 30) are working days. The law says "dias"; DL 9/2022 art. 54 counts
-- working days. Kept as it worked so far (working days) until MOP answers question 16.
update rule_set set settings = (settings::jsonb || '{"enforcementWorkingDays":true}'::jsonb)::text;

-- Art. 5(3) and 7(1): the same top official ("dirigente máximo do serviço") confirms and decides. Recorded as a new
-- settings version (history is not rewritten): the decider becomes that role, citing the law.
insert into rule_set (version, settings, note, changed_by, changed_at)
select version + 1,
       (settings::jsonb || '{"enforcementDecidedBy":"HEAD_OF_SERVICE"}'::jsonb)::text,
       'Lei 1/2025, art. 5.º(3) e 7.º(1): o mesmo dirigente máximo confirma o embargo e decide a medida.',
       'system', now()
  from rule_set
 where version = (select max(version) from rule_set)
   and settings::jsonb ->> 'enforcementDecidedBy' <> 'HEAD_OF_SERVICE';
