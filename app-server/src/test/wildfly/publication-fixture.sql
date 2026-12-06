TRUNCATE device_family, app_user, organization, rule, config_section_definition RESTART IDENTITY CASCADE;
INSERT INTO organization(id, code, display_name, email_domain, managed_id, status, record_version) VALUES (101, 'org', 'Org', 'org.test', 'org', 'ACTIVE', 0);
INSERT INTO app_user(id, organization_id, email, issuer, subject, status) VALUES (101, 101, 'a@org.test', 'i', 'a', 'ACTIVE');
INSERT INTO user_role(user_id, role_name) VALUES (101, 'ADMINISTRATOR');
INSERT INTO device_family(id, display_name, weee_6, weee_10, standard) VALUES (101, 'Family', 'category', 'category', true);
INSERT INTO device_type(id, device_family, display_name) VALUES (101, 101, 'Type');
INSERT INTO configuration_set(id, device_type_id, scope_type, display_name, created_at, created_by) VALUES (101, 101, 'GLOBAL', 'global', now(), 101);
INSERT INTO configuration_version(id, configuration_set_id, version_number, status, record_version, schema_version, created_at, created_by) VALUES (101, 101, 1, 'PUBLISHED', 0, '1.0.0', now(), 101), (102, 101, 2, 'DRAFT', 0, '1.0.0', now(), 101), (103, 101, 3, 'DRAFT', 0, '1.0.0', now(), 101);