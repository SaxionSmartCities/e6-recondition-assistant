INSERT INTO public.organization(
    id, record_version, code, email_domain, display_name, status, managed_id)
VALUES (1, 1, 'Saxion', 'saxion.nl', 'Saxion University of Applied Science', 'ACTIVE', 'mid-saxion');

INSERT INTO public.app_user(
    id, organization_id, display_name, email, issuer, status, subject)
VALUES (1, 1, 'Jaap Reitsma', 'j.reitsma@saxion.nl', 'https://care2repair.eu', 'ACTIVE', '13');

INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name,
                         description, global, organization_id, device_family_id, risk_characteristic_id)
VALUES  (1, 1, now(), 1, now(), 1,
         'power_cable', 'SAFETY_GATE', 'Is the power cable, plug, or battery connector damaged?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (2, 1, now(), 1, now(), 1,
         'burnt_smell', 'SAFETY_GATE', 'Are there signs of burning, melting, or strong burnt smell?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (3, 1, now(), 1, now(), 1,
         'leaking_battery', 'SAFETY_GATE', 'Is the battery swollen, leaking, or cracked?',
         NULL, TRUE,  NULL, NULL,
         (select id from risk_characteristic where code = 'BATTERY_PRESENT')),
        (4, 1, now(), 1, now(), 1,
         'liquid_inside', 'SAFETY_GATE', 'Is liquid visible inside the dust compartment or motor area?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (5, 1, now(), 1, now(),1,
         'housing', 'INSPECTION_POINT', 'Housing (Cracks/Seams)',
         'Instructions for housing inspection', TRUE, NULL, NULL, NULL),
        (6, 1, now(), 1,now(), 1,
         'wheels', 'INSPECTION_POINT', 'Wheels (Rotation)',
         'Instructions for wheels inspection', TRUE, NULL, NULL, NULL),
        (7, 1, now(), 1,now(), 1,
         'buttons', 'INSPECTION_POINT', 'Buttons / Switch',
         'Instructions for buttons inspection', TRUE, NULL, NULL, NULL),
        (8, 1, now(), 1,now(), 1,
         'hose', 'INSPECTION_POINT', 'Hose / Nozzle (Tears/Blockages)',
         'Instructions for hose inspection', TRUE, NULL, 204, NULL),
        (9, 1, now(), 1,now(), 1,
         'clean_container', 'APPROVED_ACTION', 'Clean dust container',
         'Details on cleaning', TRUE, NULL, 204, NULL),
        (10, 1, now(), 1,now(), 1,
         'clear_blockage', 'APPROVED_ACTION', 'Clear hose and nozzle blockages',
         'Details on clearing blockages', TRUE,  NULL, 204, NULL),
        (11, 1, now(), 1, now(), 1,
         'replace_filter', 'APPROVED_ACTION', 'Replace filter (pre-approved type only)',
         'Details on filter replacement', TRUE,  NULL, 204, NULL),
        (12, 1, now(), 1,now(), 1,
         'clean_brush', 'APPROVED_ACTION', 'Remove wrapped debris from brush roll (manual)',
         'Details on brush cleaning', TRUE, NULL, 204, NULL);

INSERT INTO public.config_section_definition (section_key, display_name, record_version, rule_type, created_at, created_by, modified_at, modified_by, organization_id)
VALUES ('initial-evidence', 'Initial Evidence', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('identification', 'Identification', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('risk-profiling', 'Risk Profiling', 1, 'SAFETY_GATE', now(), 1, now(), 1, NULL),
       ('safety-gate', 'Safety Gate', 1, 'SAFETY_GATE', now(), 1, now(), 1, NULL),
       ('visual-inspection', 'Visual Inspection', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('functional-test', 'Functional Test', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('performance-validation', 'Performance Validation', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('corrective-actions', 'Corrective Actions', 1, 'APPROVED_ACTION', now(), 1, now(), 1, NULL),
       ('reassembly', 'Reassembly', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('final-quality-gate', 'Final Quality Gate', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_family_id)
VALUES (1, now(), 1, now(), 1,
        'Household vacuum cleaners', 'GLOBAL', NULL, (SELECT id FROM device_family WHERE display_name = 'Vacuum Cleaners'));

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary)
VALUES (1, 1, now(), 1, now(), 1,
        1, 1, now(), 'PUBLISHED', 'Initial version');


INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (1, 1, now(), 1, now(), 1, 1, 'safety-gate', 'LOCKED', TRUE, 10),
       (2, 1, now(), 1, now(), 1, 1, 'visual-inspection', 'APPEND', TRUE, 20),
       (3, 1, now(), 1, now(), 1, 1, 'corrective-actions', 'APPEND', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (1, 1, 10),
       (1, 2, 20),
       (1, 3, 30),
       (1, 4, 40),
       (2, 5, 10),
       (2, 6, 20),
       (2, 7, 30),
       (2, 8, 40),
       (3, 9, 10),
       (3, 10, 20),
       (3, 12, 40);

-- Now create an organization-specific configuration set.
-- Add rule to inspect serial number tag and check with recorded one.
INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name,
                         description, global, organization_id, device_family_id)
VALUES (13, 1, now(), 1, now(), 1,
        'serial_number', 'INSPECTION_POINT', 'Validate and Photo Serial Number Tag',
        NULL, FALSE, 1 , NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_family_id)
VALUES (2, now(), 1, now(), 1,
        'Saxion household vacuum cleaners', 'ORGANIZATION', 1, (SELECT id FROM device_family WHERE display_name = 'Vacuum Cleaners'));

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary)
VALUES (2, 1, now(), 1, now(), 1,
        1, 2, now(), 'PUBLISHED',
        'Saxion override: Added Serial Number check and restricted filter replacement.');
INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (4, 1, now(), 1, now(), 1, 2, 'visual-inspection', 'APPEND', TRUE, 20),
       (5, 1, now(), 1, now(), 1, 2, 'corrective-actions', 'REPLACE', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (4, 13, 5),
       (5, 9, 10),
       (5, 10, 20),
       (5, 11, 30),
       (5, 12, 40);

-- Explicit IDs do not advance sequences. Never move an existing sequence backwards.
SELECT setval('public.organization_id_seq', GREATEST((SELECT MAX(id) FROM public.organization), (SELECT last_value FROM public.organization_id_seq)), true);
SELECT setval('public.user_id_seq', GREATEST((SELECT MAX(id) FROM public.app_user), (SELECT last_value FROM public.user_id_seq)), true);
SELECT setval('public.rule_id_seq', GREATEST((SELECT MAX(id) FROM public.rule), (SELECT last_value FROM public.rule_id_seq)), true);
SELECT setval('public.configuration_set_id_seq', GREATEST((SELECT MAX(id) FROM public.configuration_set), (SELECT last_value FROM public.configuration_set_id_seq)), true);
SELECT setval('public.configuration_version_id_seq', GREATEST((SELECT MAX(id) FROM public.configuration_version), (SELECT last_value FROM public.configuration_version_id_seq)), true);
SELECT setval('public.configuration_section_id_seq', GREATEST((SELECT MAX(id) FROM public.configuration_section), (SELECT last_value FROM public.configuration_section_id_seq)), true);
