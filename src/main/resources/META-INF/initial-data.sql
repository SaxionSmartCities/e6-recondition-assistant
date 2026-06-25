COPY public.device_family
    FROM 'E:\\Projects\\Saxion\\E6\\ReconditioningAssistant\\data\\device_family.csv'
    WITH (HEADER True, FORMAT csv, DELIMITER ';');

INSERT INTO public.app_user(
    id, organization_id, display_name, email, issuer, status, subject)
VALUES (1, null, 'Jaap Reitsma', 'j.reitsma@saxion.nl', 'https://care2repair.eu', 'ACTIVE', '13');

INSERT INTO public.organization(
    id, record_version, created_at, created_by, modified_at, modified_by, code, email_domain, name, status)
VALUES (1, 1, now(), 1, now(), 1, 'Saxion', 'saxion.nl', 'Saxion University of Applied Science', 'ACTIVE');