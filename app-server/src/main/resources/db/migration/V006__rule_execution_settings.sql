ALTER TABLE rule ADD COLUMN risk_action varchar(255);
ALTER TABLE rule ADD COLUMN fixable boolean;
ALTER TABLE rule ADD COLUMN corrective_action text;

-- Preserve the safety behavior of the seeded vacuum-cleaner rules.
UPDATE rule SET risk_action = 'LOCK_JOB' WHERE id IN (1, 2, 3, 4) AND rule_type = 'SAFETY_GATE';
UPDATE configuration_version SET schema_version = '1.0.0' WHERE id IN (1, 2) AND schema_version IS NULL;