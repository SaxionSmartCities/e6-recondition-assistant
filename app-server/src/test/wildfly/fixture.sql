TRUNCATE device_family, app_user, organization, rule, config_section_definition RESTART IDENTITY CASCADE;

INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0);
INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE');
INSERT INTO user_role(user_id, role_name) VALUES (101, 'operator');
INSERT INTO device_family(id, display_name, weee_6, weee_10, standard) VALUES (101, 'Family', 'category', 'category', true);
INSERT INTO device_type(id, device_family, display_name) VALUES (101, 101, 'Type');
INSERT INTO configuration_set(id, device_type_id, scope_type, organization_id, display_name, created_at, created_by) VALUES (101, 101, 'GLOBAL', null, 'global', now(), 101);
INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, intake_photo_required, final_photo_required, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, false, false, now(), 101);
INSERT INTO config_section_definition(section_key, display_name, phase_type, record_version, created_at, created_by) VALUES ('check', 'Check', 'SAFETY_CHECK', 0, now(), 101);
INSERT INTO rule(id, display_name, rule_key, rule_type, photo_required, hazardous_answer, record_version, created_at, created_by, global) VALUES (101, 'Check', 'check', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true), (102, 'Second', 'second', 'SAFETY_GATE', 'NO', 'YES', 0, now(), 101, true);
INSERT INTO configuration_section(id, configuration_version_id, section_definition, override_mode, sort_order, record_version, created_at, created_by) VALUES (101, 101, 'check', 'MERGE', 1, 0, now(), 101);
INSERT INTO config_section_rule(configuration_section_id, rule_id, sort_order) VALUES (101, 101, 1), (101, 102, 2);

CREATE FUNCTION harness_fail_answer() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.event_type = 'WORKFLOW_ANSWERED' THEN
    RAISE EXCEPTION 'harness injected answer failure';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER harness_fail_answer BEFORE INSERT ON job_audit_event FOR EACH ROW EXECUTE FUNCTION harness_fail_answer();