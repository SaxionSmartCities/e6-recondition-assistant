COPY public.device_family
    FROM 'E:\\Projects\\Saxion\\E6\\ReconditioningAssistant\\data\\device_family.csv'
    WITH (HEADER True, FORMAT csv, DELIMITER ';');

DROP TABLE IF EXISTS public.device_type_raw;
CREATE TABLE IF NOT EXISTS public.device_type_raw
(
    unu_key     bigint                                             NOT NULL,
    product character varying(64) COLLATE pg_catalog."default" NOT NULL,
    CONSTRAINT cs_product_unique UNIQUE (product)
);

COPY public.device_type_raw (unu_key, product)
    FROM 'E:\\Projects\\Saxion\\E6\\ReconditioningAssistant\\data\\unukeys-products.csv'
    WITH (HEADER True, FORMAT csv, DELIMITER ';');

TRUNCATE device_type CASCADE;
INSERT INTO device_type (id, display_name, device_family)
SELECT nextval('device_type_id_seq'), product, unu_key
FROM device_type_raw;

DROP TABLE IF EXISTS public.device_type_raw;

DROP TABLE IF EXISTS service_hub_category;
CREATE TABLE service_hub_category(data jsonb);
COPY service_hub_category FROM 'E:\\Projects\\Saxion\\E6\\ReconditioningAssistant\\data\\service-hub-all-device-categories.json';
DROP TABLE IF EXISTS flattened_categories;
CREATE TABLE flattened_categories AS
SELECT
    element ->> 'name' as name,
    element ->> 'urn' as urn
FROM service_hub_category,
     jsonb_array_elements(data) AS element;
UPDATE device_type
SET service_hub_urn = flattened_categories.urn
FROM flattened_categories
WHERE device_type.display_name = flattened_categories.name
  AND device_type.id > 0;

-- SELECT count(*) FROM service_hub_category;
-- SELECT
--     element ->> 'name' as name,
--     element ->> 'urn' as urn
-- FROM service_hub_category,
--      jsonb_array_elements(data) AS element;

DROP TABLE IF EXISTS flattened_categories;
DROP TABLE IF EXISTS service_hub_category;

INSERT INTO public.app_user(
    id, organization_id, display_name, email, issuer, status, subject)
VALUES (1, null, 'Jaap Reitsma', 'j.reitsma@saxion.nl', 'https://care2repair.eu', 'ACTIVE', '13');

INSERT INTO public.organization(
    id, record_version, created_at, created_by, modified_at, modified_by, code, email_domain, name, status)
VALUES (1, 1, now(), 1, now(), 1, 'Saxion', 'saxion.nl', 'Saxion University of Applied Science', 'ACTIVE');

INSERT INTO public.rule_definition (id, record_version, created_at, created_by, modified_at, modified_by,
                                    rule_key, rule_type, name,
                                    description, global, metadata, organization_id, device_family_id)
VALUES  (1, 1, now(), 1, now(), 1,
        'power_cable', 'SAFETY_GATE', 'Is the power cable, plug, or battery connector damaged?',
        NULL, TRUE, '{"risk_action": "LOCK_JOB"}', NULL, NULL),
        (2, 1, now(), 1, now(), 1,
        'burnt_smell', 'SAFETY_GATE', 'Are there signs of burning, melting, or strong burnt smell?',
        NULL, TRUE, '{"risk_action": "LOCK_JOB"}', NULL, NULL),
        (3, 1, now(), 1, now(), 1,
        'leaking_battery', 'SAFETY_GATE', 'Is the battery swollen, leaking, or cracked?',
        NULL, TRUE, '{"risk_action": "LOCK_JOB"}', NULL, NULL),
        (4, 1, now(), 1, now(), 1,
        'liquid_inside', 'SAFETY_GATE', 'Is liquid visible inside the dust compartment or motor area?',
        NULL, TRUE, '{"risk_action": "LOCK_JOB"}', NULL, NULL),
        (5, 1, now(), 1, now(),1,
        'housing', 'INSPECTION_POINT', 'Housing (Cracks/Seams)',
        'Instructions for housing inspection', TRUE, '{"photo_required": true}', NULL, NULL),
        (6, 1, now(), 1,now(), 1,
        'wheels', 'INSPECTION_POINT', 'Wheels (Rotation)',
        'Instructions for wheels inspection', TRUE, '{"photo_required": true}', NULL, NULL),
       (7, 1, now(), 1,now(), 1,
        'buttons', 'INSPECTION_POINT', 'Buttons / Switch',
        'Instructions for buttons inspection', TRUE, '{"photo_required": true}', NULL, NULL),
       (8, 1, now(), 1,now(), 1,
        'hose', 'INSPECTION_POINT', 'Hose / Nozzle (Tears/Blockages)',
        'Instructions for hose inspection', TRUE, '{"photo_required": true}', NULL, 204),
       (9, 1, now(), 1,now(), 1,
        'clean_container', 'APPROVED_ACTION', 'Clean dust container',
        'Details on cleaning', TRUE, NULL, NULL, 204),
       (10, 1, now(), 1,now(), 1,
        'clear_blockage', 'APPROVED_ACTION', 'Clear hose and nozzle blockages',
        'Details on clearing blockages', TRUE, NULL, NULL, 204),
       (11, 1, now(), 1, now(), 1,
        'replace_filter', 'APPROVED_ACTION', 'Replace filter (pre-approved type only)',
        'Details on filter replacement', TRUE, NULL, NULL, 204),
       (12, 1, now(), 1,now(), 1,
        'clean_brush', 'APPROVED_ACTION', 'Remove wrapped debris from brush roll (manual)',
        'Details on brush cleaning', TRUE, NULL, NULL, 204);

INSERT INTO public.config_section_definition (name, record_version, rule_type, created_at, created_by, modified_at, modified_by, organization_id)
VALUES ('initial-evidence', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('identification', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('risk-profiling', 1, 'SAFETY_GATE', now(), 1, now(), 1, NULL),
       ('safety-gate', 1, 'SAFETY_GATE', now(), 1, now(), 1, NULL),
       ('visual-inspection', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('functional-test', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('performance-validation', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('corrective-actions', 1, 'APPROVED_ACTION', now(), 1, now(), 1, NULL),
       ('reassembly', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL),
       ('final-quality-gate', 1, 'INSPECTION_POINT', now(), 1, now(), 1, NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      name, scope_type, organization_id, device_type_id)
VALUES (1, now(), 1, now(), 1,
        'Household vacuum cleaners', 'GLOBAL', NULL, (SELECT id FROM device_type WHERE display_name = 'Vacuum cleaner'));

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary,
                                          included_variants,
                                          excluded_variants)
VALUES (1, 1, now(), 1, now(), 1,
        1, 1, now(), 'PUBLISHED', 'Initial version',
        'Bagged and bagless canister types',
        'Stick, Handheld, Robot, Central, Industrial, Water, Carpet');


INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (1, 1, now(), 1, now(), 1, 1, 'safety-gate', 'LOCKED', TRUE, 10),
       (2, 1, now(), 1, now(), 1, 1, 'visual-inspection', 'APPEND', TRUE, 20),
       (3, 1, now(), 1, now(), 1, 1, 'corrective-actions', 'APPEND', TRUE, 30);

INSERT INTO public.config_section_rule (created_at, created_by, modified_at, modified_by,
                                        configuration_section_id, rule_definition_id, sort_order)
VALUES (now(), 1, now(), 1, 1, 1, 10),
       (now(), 1, now(), 1, 1, 2, 20),
       (now(), 1, now(), 1, 1, 3, 30),
       (now(), 1, now(), 1, 1, 4, 40),
       (now(), 1, now(), 1, 2, 5, 10),
       (now(), 1, now(), 1, 2, 6, 20),
       (now(), 1, now(), 1, 2, 7, 30),
       (now(), 1, now(), 1, 2, 8, 40),
       (now(), 1, now(), 1, 3, 9, 10),
       (now(), 1, now(), 1, 3, 10, 20),
       (now(), 1, now(), 1, 3, 12, 40);

-- Now create an organization-specific configuration set.
-- Add rule to inspect serial number tag and check with recorded one.
INSERT INTO public.rule_definition (id, record_version, created_at, created_by, modified_at, modified_by,
                                    rule_key, rule_type, name,
                                    description, global, metadata, organization_id, device_family_id)
VALUES (13, 1, now(), 1, now(), 1,
        'serial_number', 'INSPECTION_POINT', 'Validate and Photo Serial Number Tag',
        NULL, FALSE, '{"photo_required": true}', 1 , NULL);

INSERT INTO public.configuration_set (id, created_at, created_by, modified_at, modified_by,
                                      name, scope_type, organization_id, device_type_id)
VALUES (2, now(), 1, now(), 1,
        'Saxion household vacuum cleaners', 'ORGANIZATION', 1, (SELECT id FROM device_type WHERE display_name = 'Vacuum cleaner'));

INSERT INTO public.configuration_version (id, record_version, created_at, created_by, modified_at, modified_by,
                                          version_number, configuration_set_id, published_at, status, change_summary,
                                          included_variants,
                                          excluded_variants)
VALUES (2, 1, now(), 1, now(), 1,
        1, 2, now(), 'PUBLISHED',
        'Saxion override: Added Serial Number check and restricted filter replacement.',
        'Bagged and bagless canister types',
        'Stick, Handheld, Robot, Central, Industrial, Water, Carpet');
INSERT INTO public.configuration_section (id, record_version, created_at, created_by, modified_at, modified_by,
                                          configuration_version_id, section_definition, override_mode, required, sort_order)
VALUES (4, 1, now(), 1, now(), 1, 2, 'visual-inspection', 'APPEND', TRUE, 20),
       (5, 1, now(), 1, now(), 1, 2, 'corrective-actions', 'REPLACE', TRUE, 30);

INSERT INTO public.config_section_rule (created_at, created_by, modified_at, modified_by,
                                        configuration_section_id, rule_definition_id, sort_order)
VALUES (now(), 1, now(), 1, 4, 13, 5),
       (now(), 1, now(), 1, 5, 9, 10),
       (now(), 1, now(), 1, 5, 10, 20),
       (now(), 1, now(), 1, 5, 11, 30),
       (now(), 1, now(), 1, 5, 12, 40);
