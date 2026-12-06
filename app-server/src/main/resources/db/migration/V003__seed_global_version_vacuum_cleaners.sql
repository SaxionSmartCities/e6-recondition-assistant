DO $$
DECLARE
    organization_id bigint := nextval('public.organization_id_seq');
    user_id bigint := nextval('public.user_id_seq');
    vacuum_family_id bigint;
    global_set_id bigint := nextval('public.configuration_set_id_seq');
    organization_set_id bigint := nextval('public.configuration_set_id_seq');
    global_version_id bigint := nextval('public.configuration_version_id_seq');
    organization_version_id bigint := nextval('public.configuration_version_id_seq');
    safety_section_id bigint := nextval('public.configuration_section_id_seq');
    visual_section_id bigint := nextval('public.configuration_section_id_seq');
    corrective_section_id bigint := nextval('public.configuration_section_id_seq');
    organization_visual_section_id bigint := nextval('public.configuration_section_id_seq');
    organization_corrective_section_id bigint := nextval('public.configuration_section_id_seq');
    power_cable_id bigint := nextval('public.rule_id_seq');
    burnt_smell_id bigint := nextval('public.rule_id_seq');
    leaking_battery_id bigint := nextval('public.rule_id_seq');
    liquid_inside_id bigint := nextval('public.rule_id_seq');
    housing_id bigint := nextval('public.rule_id_seq');
    wheels_id bigint := nextval('public.rule_id_seq');
    buttons_id bigint := nextval('public.rule_id_seq');
    hose_id bigint := nextval('public.rule_id_seq');
    clean_container_id bigint := nextval('public.rule_id_seq');
    clear_blockage_id bigint := nextval('public.rule_id_seq');
    replace_filter_id bigint := nextval('public.rule_id_seq');
    clean_brush_id bigint := nextval('public.rule_id_seq');
    serial_number_id bigint := nextval('public.rule_id_seq');
BEGIN
SELECT id INTO STRICT vacuum_family_id FROM public.device_family WHERE display_name = 'Vacuum Cleaners';

INSERT INTO public.organization(
    id, record_version, code, email_domain, display_name, status, managed_id)
VALUES (organization_id, 1, 'Saxion', 'saxion.nl', 'Saxion University of Applied Science', 'ACTIVE', 'mid-saxion');

INSERT INTO public.app_user(
    id, organization_id, display_name, email, issuer, status, subject)
VALUES (user_id, organization_id, 'Jaap Reitsma', 'j.reitsma@saxion.nl', 'https://care2repair.eu', 'ACTIVE', '13');

INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name,
                         description, global, organization_id, device_family_id, risk_characteristic_id)
VALUES  (power_cable_id, 1, now(), user_id, now(), user_id,
         'power_cable', 'SAFETY_GATE', 'Is the power cable, plug, or battery connector damaged?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (burnt_smell_id, 1, now(), user_id, now(), user_id,
         'burnt_smell', 'SAFETY_GATE', 'Are there signs of burning, melting, or strong burnt smell?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (leaking_battery_id, 1, now(), user_id, now(), user_id,
         'leaking_battery', 'SAFETY_GATE', 'Is the battery swollen, leaking, or cracked?',
         NULL, TRUE,  NULL, NULL,
         (select id from risk_characteristic where code = 'BATTERY_PRESENT')),
        (liquid_inside_id, 1, now(), user_id, now(), user_id,
         'liquid_inside', 'SAFETY_GATE', 'Is liquid visible inside the dust compartment or motor area?',
         NULL, TRUE, NULL, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (housing_id, 1, now(), user_id, now(), user_id,
         'housing', 'INSPECTION_POINT', 'Housing (Cracks/Seams)',
         'Instructions for housing inspection', TRUE, NULL, NULL, NULL),
        (wheels_id, 1, now(), user_id, now(), user_id,
         'wheels', 'INSPECTION_POINT', 'Wheels (Rotation)',
         'Instructions for wheels inspection', TRUE, NULL, NULL, NULL),
        (buttons_id, 1, now(), user_id, now(), user_id,
         'buttons', 'INSPECTION_POINT', 'Buttons / Switch',
         'Instructions for buttons inspection', TRUE, NULL, NULL, NULL),
        (hose_id, 1, now(), user_id, now(), user_id,
         'hose', 'INSPECTION_POINT', 'Hose / Nozzle (Tears/Blockages)',
         'Instructions for hose inspection', TRUE, NULL, vacuum_family_id, NULL),
        (clean_container_id, 1, now(), user_id, now(), user_id,
         'clean_container', 'APPROVED_ACTION', 'Clean dust container',
         'Details on cleaning', TRUE, NULL, vacuum_family_id, NULL),
        (clear_blockage_id, 1, now(), user_id, now(), user_id,
         'clear_blockage', 'APPROVED_ACTION', 'Clear hose and nozzle blockages',
         'Details on clearing blockages', TRUE,  NULL, vacuum_family_id, NULL),
        (replace_filter_id, 1, now(), user_id, now(), user_id,
         'replace_filter', 'APPROVED_ACTION', 'Replace filter (pre-approved type only)',
         'Details on filter replacement', TRUE,  NULL, vacuum_family_id, NULL),
        (clean_brush_id, 1, now(), user_id, now(), user_id,
         'clean_brush', 'APPROVED_ACTION', 'Remove wrapped debris from brush roll (manual)',
         'Details on brush cleaning', TRUE, NULL, vacuum_family_id, NULL);

INSERT INTO public.config_section_definition (section_key, display_name, record_version, phase_type, created_at, created_by, modified_at, modified_by, organization_id)
VALUES ('initial-evidence', 'Initial Evidence', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('identification', 'Identification', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('risk-profiling', 'Risk Profiling', 1, 'SAFETY_CHECK', now(), user_id, now(), user_id, NULL),
       ('safety-gate', 'Safety Gate', 1, 'SAFETY_CHECK', now(), user_id, now(), user_id, NULL),
       ('visual-inspection', 'Visual Inspection', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('functional-test', 'Functional Test', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('performance-validation', 'Performance Validation', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('corrective-actions', 'Corrective Actions', 1, 'ACTION', now(), user_id, now(), user_id, NULL),
       ('reassembly', 'Reassembly', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL),
       ('final-quality-gate', 'Final Quality Gate', 1, 'INSPECTION', now(), user_id, now(), user_id, NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_family_id)
VALUES (global_set_id, now(), user_id, now(), user_id,
        'Household vacuum cleaners', 'GLOBAL', NULL, vacuum_family_id);

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary, applicability_mode)
VALUES (global_version_id, 1, now(), user_id, now(), user_id,
        1, global_set_id, now(), 'PUBLISHED', 'Initial version', 'ALL_EXCEPT');


INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (safety_section_id, 1, now(), user_id, now(), user_id, global_version_id, 'safety-gate', 'LOCKED', TRUE, 10),
       (visual_section_id, 1, now(), user_id, now(), user_id, global_version_id, 'visual-inspection', 'APPEND', TRUE, 20),
       (corrective_section_id, 1, now(), user_id, now(), user_id, global_version_id, 'corrective-actions', 'APPEND', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (safety_section_id, power_cable_id, 10),
       (safety_section_id, burnt_smell_id, 20),
       (safety_section_id, leaking_battery_id, 30),
       (safety_section_id, liquid_inside_id, 40),
       (visual_section_id, housing_id, 10),
       (visual_section_id, wheels_id, 20),
       (visual_section_id, buttons_id, 30),
       (visual_section_id, hose_id, 40),
       (corrective_section_id, clean_container_id, 10),
       (corrective_section_id, clear_blockage_id, 20),
       (corrective_section_id, clean_brush_id, 40);

-- Now create an organization-specific configuration set.
-- Add rule to inspect serial number tag and check with recorded one.
INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name,
                         description, global, organization_id, device_family_id)
VALUES (serial_number_id, 1, now(), user_id, now(), user_id,
        'serial_number', 'INSPECTION_POINT', 'Validate and Photo Serial Number Tag',
        NULL, FALSE, organization_id, NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_family_id)
VALUES (organization_set_id, now(), user_id, now(), user_id,
        'Saxion household vacuum cleaners', 'ORGANIZATION', organization_id, vacuum_family_id);

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary, applicability_mode)
VALUES (organization_version_id, 1, now(), user_id, now(), user_id,
        1, organization_set_id, now(), 'PUBLISHED',
        'Saxion override: Added Serial Number check and restricted filter replacement.', 'ALL_EXCEPT');
INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (organization_visual_section_id, 1, now(), user_id, now(), user_id, organization_version_id, 'visual-inspection', 'APPEND', TRUE, 20),
       (organization_corrective_section_id, 1, now(), user_id, now(), user_id, organization_version_id, 'corrective-actions', 'REPLACE', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (organization_visual_section_id, serial_number_id, 5),
       (organization_corrective_section_id, clean_container_id, 10),
       (organization_corrective_section_id, clear_blockage_id, 20),
       (organization_corrective_section_id, replace_filter_id, 30),
       (organization_corrective_section_id, clean_brush_id, 40);

UPDATE public.rule SET lock_job_on_unacceptable_outcome = true, safety_related = true
WHERE id IN (power_cable_id, burnt_smell_id, leaking_battery_id, liquid_inside_id);
UPDATE public.configuration_version SET schema_version = '1.0.0'
WHERE id IN (global_version_id, organization_version_id);
END $$;
