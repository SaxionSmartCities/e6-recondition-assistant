-- Keep rule.score_weight as legacy data; it is not an occurrence configuration.
ALTER TABLE public.config_section_rule ADD COLUMN score_weight numeric;