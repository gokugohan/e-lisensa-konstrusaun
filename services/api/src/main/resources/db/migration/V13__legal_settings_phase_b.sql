-- Legal settings, phase B (ADR 0016): questions 1, 3, 6 and automatic lapse (12).
-- Every stored version gets the new settings with the behaviour the system had at that time, so a case frozen on an
-- older version keeps behaving exactly as before.
update rule_set
   set settings = (settings::jsonb
       || '{"simplifiedSkipsPrelim":false,"opinionSilence":"FLAG","lateDesigns":"FLAG","archiveNoticeDays":10}'::jsonb)::text;

-- Q3, art. 15: an opinion recorded as favourable because the body did not answer within 30 working days.
alter table consultation add column tacit boolean not null default false;
