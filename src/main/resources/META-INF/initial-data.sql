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

