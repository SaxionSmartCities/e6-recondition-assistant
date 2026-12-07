DO $$
DECLARE
    vacuum_family_id bigint;
    water_vacuum_type_id bigint;
    recas_vacuum_set_id bigint := nextval('public.configuration_set_id_seq');
    recas_water_vacuum_set_id bigint := nextval('public.configuration_set_id_seq');
    recas_vacuum_version_id bigint := nextval('public.configuration_version_id_seq');
    recas_water_vacuum_version_id bigint := nextval('public.configuration_version_id_seq');
    recas_vacuum_safety_section_id bigint := nextval('public.configuration_section_id_seq');
    recas_vacuum_visual_section_id bigint := nextval('public.configuration_section_id_seq');
    recas_vacuum_corrective_section_id bigint := nextval('public.configuration_section_id_seq');
    recas_wvc_visual_section_id bigint := nextval('public.configuration_section_id_seq');
    recas_wvc_corrective_section_id bigint := nextval('public.configuration_section_id_seq');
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
    admin_org_id bigint := nextval('public.organization_id_seq');
    recas_org_id bigint := nextval('public.organization_id_seq');
    admin_user_id bigint := nextval('public.user_id_seq');
    supervisor1_user_id bigint := nextval('public.user_id_seq');
    technician1_user_id bigint := nextval('public.user_id_seq');
    operator1_user_id bigint := nextval('public.user_id_seq');


BEGIN
SELECT id INTO STRICT vacuum_family_id FROM public.device_family WHERE display_name = 'Vacuum Cleaners';
SELECT id INTO STRICT water_vacuum_type_id FROM public.device_type WHERE display_name = 'Water vacuum cleaner' AND device_family = vacuum_family_id;

INSERT INTO public.organization(
    id, record_version, code, email_domain, display_name, status, managed_id)
VALUES (admin_org_id, 1, 'Care2Repair-NL', 'care2repair.nl', 'Care2Repair NL', 'ACTIVE', '2cc3b439-4e2b-4cf0-8cc1-e18bab375c2e'),
       (recas_org_id, 1, 'Recas', 'recas.nl', 'Reconditioning Assistant Service', 'ACTIVE', 'e89b071c-b75f-4336-b9a2-25b3d2de7fce');

INSERT INTO public.app_user(
    id, organization_id, display_name, email, issuer, status, subject)
VALUES (admin_user_id, admin_org_id, 'Admini Strator', 'ra-admin@care2repair.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'ACTIVE', '2a5791ac-fea5-46b4-b906-7265ec27fef2'),
       (supervisor1_user_id, recas_org_id, 'Jon Super', 'supervisor1@recas.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'ACTIVE', '28e0606b-4b41-42dc-85e9-2b20cb073aaa'),
       (technician1_user_id, recas_org_id, 'Willem Wever', 'technician1@recas.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'ACTIVE', 'eb1ffb77-a02e-4491-84eb-51db110f8b92'),
       (operator1_user_id, recas_org_id, 'John Doe', 'operator1@recas.nl', 'https://idm.data-ai-lab.nl/realms/recaf', 'ACTIVE', 'c0d10226-c1dd-4a65-aa55-56fa92812efe');

INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name, hazardous_answer,
                         description, global, organization_id, device_family_id, risk_characteristic_id)
VALUES  (power_cable_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'power_cable', 'SAFETY_GATE', 'Is the power cable, plug, or battery connector damaged?', 'YES',
         NULL, TRUE, recas_org_id, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (burnt_smell_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'burnt_smell', 'SAFETY_GATE', 'Are there signs of burning, melting, or strong burnt smell?', 'YES',
         NULL, TRUE, recas_org_id, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (leaking_battery_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'leaking_battery', 'SAFETY_GATE', 'Is the battery swollen, leaking, or cracked?', 'YES',
         NULL, TRUE,  recas_org_id, NULL,
         (select id from risk_characteristic where code = 'BATTERY_PRESENT')),
        (liquid_inside_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'liquid_inside', 'SAFETY_GATE', 'Is liquid visible inside the dust compartment or motor area?', 'YES',
         NULL, TRUE, recas_org_id, NULL,
         (select id from risk_characteristic where code = 'MAINS_VOLTAGE_EXPOSURE')),
        (housing_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'housing', 'INSPECTION_POINT', 'Housing (Cracks/Seams)', NULL,
         'Instructions for housing inspection', TRUE, recas_org_id, NULL, NULL),
        (wheels_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'wheels', 'INSPECTION_POINT', 'Wheels (Rotation)', NULL,
         'Instructions for wheels inspection', TRUE, recas_org_id, NULL, NULL),
        (buttons_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'buttons', 'INSPECTION_POINT', 'Buttons / Switch', NULL,
         'Instructions for buttons inspection', TRUE, recas_org_id, NULL, NULL),
        (hose_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'hose', 'INSPECTION_POINT', 'Hose / Nozzle (Tears/Blockages)', NULL,
         'Instructions for hose inspection', FALSE, recas_org_id, vacuum_family_id, NULL),
        (clean_container_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'clean_container', 'APPROVED_ACTION', 'Clean dust container', NULL,
         'Details on cleaning', FALSE, recas_org_id, vacuum_family_id, NULL),
        (clear_blockage_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'clear_blockage', 'APPROVED_ACTION', 'Clear hose and nozzle blockages', NULL,
         'Details on clearing blockages', FALSE,  recas_org_id, vacuum_family_id, NULL),
        (replace_filter_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'replace_filter', 'APPROVED_ACTION', 'Replace filter (pre-approved type only)', NULL,
         'Details on filter replacement', FALSE,  recas_org_id, vacuum_family_id, NULL),
        (clean_brush_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
         'clean_brush', 'APPROVED_ACTION', 'Remove wrapped debris from brush roll (manual)', NULL,
         'Details on brush cleaning', FALSE, recas_org_id, vacuum_family_id, NULL);

INSERT INTO public.config_section_definition (section_key, display_name, record_version, phase_type, created_at, created_by, modified_at, modified_by, organization_id)
VALUES 
       ('safety-gate', 'Safety Gate', 1, 'SAFETY_CHECK', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('visual-inspection', 'Visual Inspection', 1, 'INSPECTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('functional-test', 'Functional Test', 1, 'INSPECTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('performance-validation', 'Performance Validation', 1, 'INSPECTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('corrective-actions', 'Corrective Actions', 1, 'ACTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('reassembly', 'Reassembly', 1, 'INSPECTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id),
       ('final-quality-gate', 'Final Quality Gate', 1, 'INSPECTION', now(), supervisor1_user_id, now(), supervisor1_user_id, recas_org_id);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_family_id)
VALUES (recas_vacuum_set_id, now(), supervisor1_user_id, now(), supervisor1_user_id,
        'Household vacuum cleaners', 'ORGANIZATION', recas_org_id, vacuum_family_id);

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary)
VALUES (recas_vacuum_version_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
        1, recas_vacuum_set_id, now(), 'PUBLISHED', 'Initial version');


INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (recas_vacuum_safety_section_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id, recas_vacuum_version_id, 'safety-gate', 'LOCKED', TRUE, 10),
       (recas_vacuum_visual_section_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id, recas_vacuum_version_id, 'visual-inspection', 'APPEND', TRUE, 20),
       (recas_vacuum_corrective_section_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id, recas_vacuum_version_id, 'corrective-actions', 'APPEND', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (recas_vacuum_safety_section_id, power_cable_id, 10),
       (recas_vacuum_safety_section_id, burnt_smell_id, 20),
       (recas_vacuum_safety_section_id, leaking_battery_id, 30),
       (recas_vacuum_safety_section_id, liquid_inside_id, 40),
       (recas_vacuum_visual_section_id, housing_id, 10),
       (recas_vacuum_visual_section_id, wheels_id, 20),
       (recas_vacuum_visual_section_id, buttons_id, 30),
       (recas_vacuum_visual_section_id, hose_id, 40),
       (recas_vacuum_corrective_section_id, clean_container_id, 10),
       (recas_vacuum_corrective_section_id, clear_blockage_id, 20),
       (recas_vacuum_corrective_section_id, clean_brush_id, 40);

-- Now create an organization-specific configuration set.
-- Add rule to inspect serial number tag and check with recorded one.
INSERT INTO public.rule (id, record_version, created_at, created_by, modified_at, modified_by,
                         rule_key, rule_type, display_name,
                         description, global, organization_id, device_family_id)
VALUES (serial_number_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
        'serial_number', 'INSPECTION_POINT', 'Is Serial Number Tag present?',
        NULL, TRUE, recas_org_id, NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      display_name, scope_type, organization_id, device_type_id)
VALUES (recas_water_vacuum_set_id, now(), supervisor1_user_id, now(), supervisor1_user_id,
        'Water vacuum cleaners', 'ORGANIZATION', recas_org_id, water_vacuum_type_id);

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary)
VALUES (recas_water_vacuum_version_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
        1, recas_water_vacuum_set_id, now(), 'PUBLISHED',
        'Water vacuum cleaner: Added Serial Number check and added filter replacement.');
INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (recas_wvc_visual_section_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
        recas_water_vacuum_version_id, 'visual-inspection', 'APPEND', TRUE, 20),
       (recas_wvc_corrective_section_id, 1, now(), supervisor1_user_id, now(), supervisor1_user_id,
        recas_water_vacuum_version_id, 'corrective-actions', 'MERGE', TRUE, 30);

INSERT INTO public.config_section_rule (configuration_section_id, rule_id, sort_order)
VALUES (recas_wvc_visual_section_id, serial_number_id, 5),
       (recas_wvc_corrective_section_id, replace_filter_id, 30);

UPDATE public.rule SET lock_job_on_unacceptable_outcome = true, safety_related = true WHERE rule_type = 'SAFETY_GATE';

UPDATE public.configuration_version SET schema_version = '1.0.0' WHERE id > 0;
END $$;
