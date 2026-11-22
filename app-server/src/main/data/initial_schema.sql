--
-- PostgreSQL database dump
--

\restrict 1dpLpu0kJWDtykgneV6qdBkvmLx0j3dkoS31gd3AR6DgO95KnIeiIYqdvDl4Mrf

-- Dumped from database version 17.10
-- Dumped by pg_dump version 17.10

-- Started on 2026-11-22 23:08:45

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- TOC entry 229 (class 1259 OID 142985)
-- Name: app_user; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.app_user (
    id bigint NOT NULL,
    organization_id bigint,
    display_name character varying(255),
    email character varying(255) NOT NULL,
    issuer character varying(255) NOT NULL,
    status character varying(255) NOT NULL,
    subject character varying(255) NOT NULL,
    CONSTRAINT app_user_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DISABLED'::character varying])::text[])))
);


ALTER TABLE public.app_user OWNER TO ra;

--
-- TOC entry 230 (class 1259 OID 142997)
-- Name: approval_rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.approval_rule (
    record_version integer NOT NULL,
    requires_second_approval boolean,
    created_at timestamp with time zone DEFAULT now(),
    id bigint NOT NULL,
    organization_id bigint,
    min_approver_role character varying(255) NOT NULL,
    scope_type character varying(255) NOT NULL
);


ALTER TABLE public.approval_rule OWNER TO ra;

--
-- TOC entry 219 (class 1259 OID 142975)
-- Name: approval_rule_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.approval_rule_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.approval_rule_id_seq OWNER TO ra;

--
-- TOC entry 231 (class 1259 OID 143005)
-- Name: config_section_definition; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.config_section_definition (
    record_version integer NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    organization_id bigint,
    display_name character varying(255) NOT NULL,
    rule_type character varying(255) NOT NULL,
    section_key character varying(255) NOT NULL,
    CONSTRAINT config_section_definition_rule_type_check CHECK (((rule_type)::text = ANY ((ARRAY['SAFETY_GATE'::character varying, 'INSPECTION_POINT'::character varying, 'APPROVED_ACTION'::character varying])::text[])))
);


ALTER TABLE public.config_section_definition OWNER TO ra;

--
-- TOC entry 232 (class 1259 OID 143013)
-- Name: config_section_rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.config_section_rule (
    sort_order integer,
    configuration_section_id bigint NOT NULL,
    rule_id bigint NOT NULL
);


ALTER TABLE public.config_section_rule OWNER TO ra;

--
-- TOC entry 233 (class 1259 OID 143018)
-- Name: configuration_change_log; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_change_log (
    record_version integer NOT NULL,
    changed_at timestamp with time zone DEFAULT now(),
    changed_by_user_id bigint,
    configuration_version_id bigint NOT NULL,
    id bigint NOT NULL,
    action_type character varying(255) NOT NULL,
    details_json jsonb,
    CONSTRAINT configuration_change_log_action_type_check CHECK (((action_type)::text = ANY ((ARRAY['CREATE'::character varying, 'SUBMIT'::character varying, 'APPROVE'::character varying, 'PUBLISH'::character varying, 'RETIRE'::character varying, 'UPDATE'::character varying])::text[])))
);


ALTER TABLE public.configuration_change_log OWNER TO ra;

--
-- TOC entry 220 (class 1259 OID 142976)
-- Name: configuration_change_log_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.configuration_change_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.configuration_change_log_id_seq OWNER TO ra;

--
-- TOC entry 234 (class 1259 OID 143027)
-- Name: configuration_media_reference; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_media_reference (
    configuration_version_id bigint NOT NULL,
    media_asset_id bigint NOT NULL,
    rule_id bigint,
    section_definition character varying(255) NOT NULL,
    usage_role character varying(255) NOT NULL
);


ALTER TABLE public.configuration_media_reference OWNER TO ra;

--
-- TOC entry 235 (class 1259 OID 143034)
-- Name: configuration_payload; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_payload (
    record_version integer NOT NULL,
    configuration_version_id bigint NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    payload character varying(1048576) NOT NULL,
    checksum character varying(255),
    schema_version character varying(255) NOT NULL
);


ALTER TABLE public.configuration_payload OWNER TO ra;

--
-- TOC entry 236 (class 1259 OID 143041)
-- Name: configuration_section; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_section (
    record_version integer NOT NULL,
    required boolean,
    sort_order integer,
    configuration_version_id bigint NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    id bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    override_mode character varying(255) NOT NULL,
    section_definition character varying(255) NOT NULL,
    CONSTRAINT configuration_section_override_mode_check CHECK (((override_mode)::text = ANY ((ARRAY['INHERIT'::character varying, 'REPLACE'::character varying, 'MERGE'::character varying, 'APPEND'::character varying, 'LOCKED'::character varying])::text[])))
);


ALTER TABLE public.configuration_section OWNER TO ra;

--
-- TOC entry 221 (class 1259 OID 142977)
-- Name: configuration_section_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.configuration_section_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.configuration_section_id_seq OWNER TO ra;

--
-- TOC entry 237 (class 1259 OID 143049)
-- Name: configuration_set; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_set (
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    device_type_id bigint NOT NULL,
    id bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    organization_id bigint,
    display_name character varying(255) NOT NULL,
    scope_type character varying(255) NOT NULL,
    CONSTRAINT configuration_set_scope_type_check CHECK (((scope_type)::text = ANY ((ARRAY['GLOBAL'::character varying, 'ORGANIZATION'::character varying, 'SITE'::character varying])::text[])))
);


ALTER TABLE public.configuration_set OWNER TO ra;

--
-- TOC entry 222 (class 1259 OID 142978)
-- Name: configuration_set_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.configuration_set_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.configuration_set_id_seq OWNER TO ra;

--
-- TOC entry 238 (class 1259 OID 143059)
-- Name: configuration_version; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_version (
    record_version integer NOT NULL,
    version_number integer NOT NULL,
    approved_at timestamp(6) with time zone,
    approved_by_user_id bigint,
    configuration_set_id bigint NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    effective_from timestamp(6) with time zone,
    effective_to timestamp(6) with time zone,
    id bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    published_at timestamp(6) with time zone,
    change_summary character varying(255),
    metadata jsonb,
    schema_version character varying(255),
    status character varying(255) NOT NULL,
    CONSTRAINT configuration_version_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PENDING_APPROVAL'::character varying, 'APPROVED'::character varying, 'PUBLISHED'::character varying, 'RETIRED'::character varying])::text[])))
);


ALTER TABLE public.configuration_version OWNER TO ra;

--
-- TOC entry 223 (class 1259 OID 142979)
-- Name: configuration_version_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.configuration_version_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.configuration_version_id_seq OWNER TO ra;

--
-- TOC entry 239 (class 1259 OID 143069)
-- Name: device_family; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.device_family (
    standard boolean NOT NULL,
    id bigint NOT NULL,
    display_name character varying(64) NOT NULL,
    weee_10 character varying(64) NOT NULL,
    weee_6 character varying(64) NOT NULL,
    explanation character varying(256)
);


ALTER TABLE public.device_family OWNER TO ra;

--
-- TOC entry 240 (class 1259 OID 143074)
-- Name: device_type; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.device_type (
    device_family bigint NOT NULL,
    id bigint NOT NULL,
    display_name character varying(64) NOT NULL,
    service_hub_urn character varying(64)
);


ALTER TABLE public.device_type OWNER TO ra;

--
-- TOC entry 224 (class 1259 OID 142980)
-- Name: device_type_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.device_type_id_seq
    START WITH 50
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.device_type_id_seq OWNER TO ra;

--
-- TOC entry 241 (class 1259 OID 143081)
-- Name: media_asset; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.media_asset (
    created_at timestamp with time zone DEFAULT now(),
    id bigint NOT NULL,
    caption character varying(255),
    checksum character varying(255),
    media_type character varying(255) NOT NULL,
    storage_uri character varying(255) NOT NULL
);


ALTER TABLE public.media_asset OWNER TO ra;

--
-- TOC entry 225 (class 1259 OID 142981)
-- Name: media_asset_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.media_asset_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.media_asset_id_seq OWNER TO ra;

--
-- TOC entry 242 (class 1259 OID 143089)
-- Name: organization; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.organization (
    record_version integer NOT NULL,
    id bigint NOT NULL,
    code character varying(255) NOT NULL,
    display_name character varying(255) NOT NULL,
    email_domain character varying(255) NOT NULL,
    managed_id character varying(255) NOT NULL,
    status character varying(255) NOT NULL,
    CONSTRAINT organization_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


ALTER TABLE public.organization OWNER TO ra;

--
-- TOC entry 226 (class 1259 OID 142982)
-- Name: organization_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.organization_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.organization_id_seq OWNER TO ra;

--
-- TOC entry 243 (class 1259 OID 143101)
-- Name: rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.rule (
    global boolean,
    record_version integer NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint NOT NULL,
    device_family_id bigint,
    id bigint NOT NULL,
    modified_at timestamp(6) with time zone,
    modified_by bigint,
    organization_id bigint,
    description character varying(255),
    display_name character varying(255) NOT NULL,
    metadata jsonb,
    rule_key character varying(255) NOT NULL,
    rule_type character varying(255) NOT NULL,
    schema_version character varying(255),
    CONSTRAINT rule_rule_type_check CHECK (((rule_type)::text = ANY ((ARRAY['SAFETY_GATE'::character varying, 'INSPECTION_POINT'::character varying, 'APPROVED_ACTION'::character varying])::text[])))
);


ALTER TABLE public.rule OWNER TO ra;

--
-- TOC entry 227 (class 1259 OID 142983)
-- Name: rule_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.rule_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.rule_id_seq OWNER TO ra;

--
-- TOC entry 244 (class 1259 OID 143109)
-- Name: rule_media_reference; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.rule_media_reference (
    media_asset_id bigint NOT NULL,
    rule_id bigint NOT NULL,
    usage_role character varying(255) NOT NULL
);


ALTER TABLE public.rule_media_reference OWNER TO ra;

--
-- TOC entry 228 (class 1259 OID 142984)
-- Name: user_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.user_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.user_id_seq OWNER TO ra;

--
-- TOC entry 245 (class 1259 OID 143114)
-- Name: user_role; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.user_role (
    user_id bigint NOT NULL,
    role_name character varying(255)
);


ALTER TABLE public.user_role OWNER TO ra;

--
-- TOC entry 5065 (class 0 OID 142985)
-- Dependencies: 229
-- Data for Name: app_user; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.app_user (id, organization_id, display_name, email, issuer, status, subject) FROM stdin;
1	1	Jaap Reitsma	j.reitsma@saxion.nl	https://care2repair.eu	ACTIVE	13
2	2	\N	supervisor1@recas.nl	https://idm.data-ai-lab.nl/realms/recaf	ACTIVE	28e0606b-4b41-42dc-85e9-2b20cb073aaa
\.


--
-- TOC entry 5066 (class 0 OID 142997)
-- Dependencies: 230
-- Data for Name: approval_rule; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.approval_rule (record_version, requires_second_approval, created_at, id, organization_id, min_approver_role, scope_type) FROM stdin;
\.


--
-- TOC entry 5067 (class 0 OID 143005)
-- Dependencies: 231
-- Data for Name: config_section_definition; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.config_section_definition (record_version, created_at, created_by, modified_at, modified_by, organization_id, display_name, rule_type, section_key) FROM stdin;
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Initial Evidence	INSPECTION_POINT	initial-evidence
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Identification	INSPECTION_POINT	identification
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Risk Profiling	SAFETY_GATE	risk-profiling
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Safety Gate	SAFETY_GATE	safety-gate
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Visual Inspection	INSPECTION_POINT	visual-inspection
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Functional Test	INSPECTION_POINT	functional-test
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Performance Validation	INSPECTION_POINT	performance-validation
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Corrective Actions	APPROVED_ACTION	corrective-actions
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Reassembly	INSPECTION_POINT	reassembly
1	2026-11-20 09:49:59.393237+01	1	2026-11-20 09:49:59.393237+01	1	\N	Final Quality Gate	INSPECTION_POINT	final-quality-gate
\.


--
-- TOC entry 5068 (class 0 OID 143013)
-- Dependencies: 232
-- Data for Name: config_section_rule; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.config_section_rule (sort_order, configuration_section_id, rule_id) FROM stdin;
10	1	1
20	1	2
30	1	3
40	1	4
10	2	5
20	2	6
30	2	7
40	2	8
10	3	9
20	3	10
40	3	12
5	4	13
10	5	9
20	5	10
30	5	11
40	5	12
\.


--
-- TOC entry 5069 (class 0 OID 143018)
-- Dependencies: 233
-- Data for Name: configuration_change_log; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_change_log (record_version, changed_at, changed_by_user_id, configuration_version_id, id, action_type, details_json) FROM stdin;
\.


--
-- TOC entry 5070 (class 0 OID 143027)
-- Dependencies: 234
-- Data for Name: configuration_media_reference; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_media_reference (configuration_version_id, media_asset_id, rule_id, section_definition, usage_role) FROM stdin;
\.


--
-- TOC entry 5071 (class 0 OID 143034)
-- Dependencies: 235
-- Data for Name: configuration_payload; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_payload (record_version, configuration_version_id, created_at, created_by, modified_at, modified_by, payload, checksum, schema_version) FROM stdin;
0	1	2026-11-20 09:51:58.071461+01	2	\N	\N	{"id":1,"versionNumber":1,"schemaVersion":"1.0.0","metadata":{"risk_profile":{"hazards":["Mains voltage exposure","Fast-moving parts (motor/brush roll)"],"risk_level":"Medium"},"excluded_variants":["Robot","Central","Industrial"],"included_variants":["Bagged","Bagless","Corded Stick","Cordless Stick (removable battery)"],"classification_rules":[{"code":"A","label":"Reconditioned - Fully Functional"},{"code":"B","label":"Reconditioned - Cosmetic Wear"},{"code":"C","label":"Limited Functionality"},{"code":"REJECT","label":"Safety or functional failure"}]},"configurationSet":{"displayName":"Household vacuum cleaners","deviceType":{"id":164,"displayName":"Vacuum cleaner"}},"configurationSections":[{"id":1,"sectionDefinition":{"sectionKey":"safety-gate","displayName":"Safety Gate","ruleType":"SAFETY_GATE"},"sortOrder":10,"rules":[{"id":1,"ruleKey":"power_cable","ruleType":"SAFETY_GATE","schemaVersion":"1.0.0","displayName":"Is the power cable, plug, or battery connector damaged?","metadata":{"risk_action":"LOCK_JOB"},"sortOrder":10},{"id":2,"ruleKey":"burnt_smell","ruleType":"SAFETY_GATE","schemaVersion":"1.0.0","displayName":"Are there signs of burning, melting, or strong burnt smell?","metadata":{"risk_action":"LOCK_JOB"},"sortOrder":20},{"id":3,"ruleKey":"leaking_battery","ruleType":"SAFETY_GATE","schemaVersion":"1.0.0","displayName":"Is the battery swollen, leaking, or cracked?","metadata":{"risk_action":"LOCK_JOB"},"sortOrder":30},{"id":4,"ruleKey":"liquid_inside","ruleType":"SAFETY_GATE","schemaVersion":"1.0.0","displayName":"Is liquid visible inside the dust compartment or motor area?","metadata":{"risk_action":"LOCK_JOB"},"sortOrder":40}]},{"id":2,"sectionDefinition":{"sectionKey":"visual-inspection","displayName":"Visual Inspection","ruleType":"INSPECTION_POINT"},"sortOrder":20,"rules":[{"id":5,"ruleKey":"housing","ruleType":"INSPECTION_POINT","schemaVersion":"1.0.0","displayName":"Housing (Cracks/Seams)","description":"Instructions for housing inspection","metadata":{"photo_required":true},"sortOrder":10},{"id":6,"ruleKey":"wheels","ruleType":"INSPECTION_POINT","schemaVersion":"1.0.0","displayName":"Wheels (Rotation)","description":"Instructions for wheels inspection","metadata":{"photo_required":true},"sortOrder":20},{"id":7,"ruleKey":"buttons","ruleType":"INSPECTION_POINT","schemaVersion":"1.0.0","displayName":"Buttons / Switch","description":"Instructions for buttons inspection","metadata":{"photo_required":true},"sortOrder":30},{"id":8,"ruleKey":"hose","ruleType":"INSPECTION_POINT","schemaVersion":"1.0.0","displayName":"Hose / Nozzle (Tears/Blockages)","description":"Instructions for hose inspection","metadata":{"photo_required":true},"sortOrder":40}]},{"id":3,"sectionDefinition":{"sectionKey":"corrective-actions","displayName":"Corrective Actions","ruleType":"APPROVED_ACTION"},"sortOrder":30,"rules":[{"id":9,"ruleKey":"clean_container","ruleType":"APPROVED_ACTION","displayName":"Clean dust container","description":"Details on cleaning","sortOrder":10},{"id":10,"ruleKey":"clear_blockage","ruleType":"APPROVED_ACTION","displayName":"Clear hose and nozzle blockages","description":"Details on clearing blockages","sortOrder":20},{"id":12,"ruleKey":"clean_brush","ruleType":"APPROVED_ACTION","displayName":"Remove wrapped debris from brush roll (manual)","description":"Details on brush cleaning","sortOrder":40}]}],"sourceConfigurations":[{"id":1,"versionNumber":1,"status":"PUBLISHED","configurationSet":{"id":1,"displayName":"Household vacuum cleaners","scopeType":"GLOBAL"}}]}	fdXYyibGTot7wiU/GlYNP+ldVD/tkQrUHHy71Xl1Q70=	1.0.0
\.


--
-- TOC entry 5072 (class 0 OID 143041)
-- Dependencies: 236
-- Data for Name: configuration_section; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_section (record_version, required, sort_order, configuration_version_id, created_at, created_by, id, modified_at, modified_by, override_mode, section_definition) FROM stdin;
1	t	10	1	2026-11-20 09:49:59.406858+01	1	1	2026-11-20 09:49:59.406858+01	1	LOCKED	safety-gate
1	t	20	1	2026-11-20 09:49:59.406858+01	1	2	2026-11-20 09:49:59.406858+01	1	APPEND	visual-inspection
1	t	30	1	2026-11-20 09:49:59.406858+01	1	3	2026-11-20 09:49:59.406858+01	1	APPEND	corrective-actions
1	t	20	2	2026-11-20 09:49:59.419807+01	1	4	2026-11-20 09:49:59.419807+01	1	APPEND	visual-inspection
1	t	30	2	2026-11-20 09:49:59.419807+01	1	5	2026-11-20 09:49:59.419807+01	1	REPLACE	corrective-actions
\.


--
-- TOC entry 5073 (class 0 OID 143049)
-- Dependencies: 237
-- Data for Name: configuration_set; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_set (created_at, created_by, device_type_id, id, modified_at, modified_by, organization_id, display_name, scope_type) FROM stdin;
2026-11-20 09:49:59.396968+01	1	164	1	2026-11-20 09:49:59.396968+01	1	\N	Household vacuum cleaners	GLOBAL
2026-11-20 09:49:59.416992+01	1	164	2	2026-11-20 09:49:59.416992+01	1	1	Saxion household vacuum cleaners	ORGANIZATION
\.


--
-- TOC entry 5074 (class 0 OID 143059)
-- Dependencies: 238
-- Data for Name: configuration_version; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.configuration_version (record_version, version_number, approved_at, approved_by_user_id, configuration_set_id, created_at, created_by, effective_from, effective_to, id, modified_at, modified_by, published_at, change_summary, metadata, schema_version, status) FROM stdin;
1	1	\N	\N	1	2026-11-20 09:49:59.402106+01	1	\N	\N	1	2026-11-20 09:49:59.402106+01	1	2026-11-20 09:49:59.402106+01	Initial version	{"risk_profile": {"hazards": ["Mains voltage exposure", "Fast-moving parts (motor/brush roll)"], "risk_level": "Medium"}, "excluded_variants": ["Robot", "Central", "Industrial"], "included_variants": ["Bagged", "Bagless", "Corded Stick", "Cordless Stick (removable battery)"], "classification_rules": [{"code": "A", "label": "Reconditioned - Fully Functional"}, {"code": "B", "label": "Reconditioned - Cosmetic Wear"}, {"code": "C", "label": "Limited Functionality"}, {"code": "REJECT", "label": "Safety or functional failure"}]}	1.0.0	PUBLISHED
1	1	\N	\N	2	2026-11-20 09:49:59.418573+01	1	\N	\N	2	2026-11-20 09:49:59.418573+01	1	2026-11-20 09:49:59.418573+01	Saxion override: Added Serial Number check and restricted filter replacement.	{"classification_rules": [{"code": "A", "label": "Reconditioned - Fully Functional"}, {"code": "B", "label": "Reconditioned - Slight Wear"}, {"code": "C", "label": "Limited Functionality"}, {"code": "REJECT", "label": "Safety or functional failure"}]}	1.0.0	PUBLISHED
\.


--
-- TOC entry 5075 (class 0 OID 143069)
-- Dependencies: 239
-- Data for Name: device_family; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.device_family (standard, id, display_name, weee_10, weee_6, explanation) FROM stdin;
f	1	Central Heating	Large household appliances	Large equipment	(household installed)
f	2	Photovoltaic Panels	Consumer equipment	Large equipment	(incl. inverters)
f	101	Professional Heating & Ventilation	Large household appliances	Large equipment	(excl. cooling equipment)
t	102	Dishwashers	Large household appliances	Large equipment	\N
t	103	Kitchen equipment	Large household appliances	Large equipment	(e.g. large furnaces, ovens, cooking equipment)
t	104	Washing Machines	Large household appliances	Large equipment	(incl. combined dryers)
t	105	Dryers	Large household appliances	Large equipment	(wash dryers, centrifuges)
t	106	Household Heating & Ventilation	Large household appliances	Large equipment	(e.g. hoods, ventilators, space heaters)
t	108	Fridges	Large household appliances	Temperature exchange equipment	(incl. combi-fridges)
t	109	Freezers	Large household appliances	Temperature exchange equipment	\N
t	111	Air Conditioners	Large household appliances	Temperature exchange equipment	(household installed and portable)
t	112	Other cooling equipment	Large household appliances	Temperature exchange equipment	(e.g. dehumidifiers, heat pump dryers)
f	113	Professional cooling equipment	Large household appliances	Temperature exchange equipment	(e.g. large air conditioners, cooling displays)
t	114	Microwaves	Large household appliances	Small equipment	(incl. combined, excl. grills)
t	201	Other small household equipment	Small household appliances	Small equipment	(e.g. small ventilators, irons, clocks, adapters)
t	202	Equipment for food preparation	Small household appliances	Small equipment	(e.g. toaster, grills, food processing, frying pans)
t	203	Small household equipment for hot water preparation	Small household appliances	Small equipment	(e.g. coffee, tea, water cookers)
t	204	Vacuum Cleaners	Small household appliances	Small equipment	(excl. professional)
t	205	Personal Care equipment	Small household appliances	Small equipment	(e.g. toothbrushes, hairdryers, razors)
t	301	Small IT equipment	IT and telecommunications equipment	Small IT	(e.g. routers, mice, keyboards, external drives & accessories)
t	302	Desktop PCs	IT and telecommunications equipment	Small IT	(excl. monitors, accessories)
t	303	Laptops	IT and telecommunications equipment	Screens and monitors	(incl. tablets)
t	304	Printers	IT and telecommunications equipment	Small IT	(e.g. scanners, multi -functionals, faxes)
t	305	Telecommunication equipment	IT and telecommunications equipment	Small IT	(e.g. cordless phones, answering machines)
t	306	Mobile Phones	IT and telecommunications equipment	Small IT	(incl. smartphones, pagers)
f	307	Professional IT equipment	IT and telecommunications equipment	Large equipment	(e.g. servers, routers, data storage, copiers)
t	308	Cathode Ray Tube Monitors	IT and telecommunications equipment	Screens and monitors	\N
t	309	Flat Display Panel Monitors	IT and telecommunications equipment	Screens and monitors	(LCD, LED)
t	401	Small Consumer Electronics	Consumer equipment	Small equipment	(e.g. headphones, remote controls)
t	402	Portable Audio & Video	Consumer equipment	Small equipment	(e.g. MP3, e-readers, car navigation)
t	403	Music Instruments, Radio, Hi-Fi	Consumer equipment	Small equipment	(incl. audio sets)
t	404	Video	Consumer equipment	Small equipment	(e.g. Video recorders, DVD, Blue Ray, set-top boxes) and projectors
t	405	Speakers	Consumer equipment	Small equipment	\N
t	406	Cameras	Consumer equipment	Small equipment	(e.g. camcorders, photo & digital still cameras)
t	407	Cathode Ray Tube TVs	Consumer equipment	Screens and monitors	\N
t	408	Flat Display Panel TVs	Consumer equipment	Screens and monitors	(LCD, LED, Plasma)
t	501	Small lighting equipment	Lighting equipment	Small equipment	(excl. LED & incandescent)
t	502	Compact Fluorescent Lamps	Lighting equipment	Lamps	(incl. retrofit & non-retrofit)
t	503	Straight Tube Fluorescent Lamps	Lighting equipment	Lamps	\N
f	504	Special Lamps	Lighting equipment	Lamps	(e.g. professional mercury, high & low pressure sodium)
t	505	LED Lamps	Lighting equipment	Lamps	(incl. retrofit LED lamps)
t	506	Household Luminaires	Lighting equipment	Small equipment	(incl. household incandescent fittings & household LED luminaires)
f	507	Professional Luminaires	Lighting equipment	Small equipment	(offices, public space, industry)
t	601	Household Tools	Electrical and electronic tools	Small equipment	(e.g. drills, saws, high pressure cleaners, lawn mowers)
f	602	Professional Tools	Electrical and electronic tools	Large equipment	(e.g. for welding, soldering, milling)
t	701	Toys	Toys	Small equipment	(e.g. car racing sets, electric trains, music toys, biking computers, drones)
t	702	Game Consoles	Toys	Small IT	\N
t	703	Leisure equipment	Toys	Large equipment	(e.g. sports equipment, electric bikes, juke boxes)
t	801	Household medical equipment	Medical devices	Small equipment	(e.g. thermometers, blood pressure meters)
f	802	Professional medical equipment	Medical devices	Large equipment	(e.g. hospital, dentist, diagnostics)
t	901	Household Monitoring & Control equipment	Monitoring and control instruments	Small equipment	(alarm, heat, smoke, excl. screens)
f	902	Professional Monitoring & Control equipment	Monitoring and control instruments	Large equipment	(e.g. laboratory, control panels)
f	1001	Non-cooled Dispensers	Automatic dispensers	Large equipment	(e.g. for vending, hot drinks, tickets, money)
f	1002	Cooled Dispensers	Automatic dispensers	Temperature exchange equipment	(e.g. for vending, cold drinks)
\.


--
-- TOC entry 5076 (class 0 OID 143074)
-- Dependencies: 240
-- Data for Name: device_type; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.device_type (device_family, id, display_name, service_hub_urn) FROM stdin;
109	63	Ice cube maker	urn:care2repair:category:30
111	64	Air conditioner	urn:care2repair:category:31
111	65	Air freshener / Air purifier	urn:care2repair:category:32
112	66	Dehumidifier	urn:care2repair:category:33
112	67	Wash dryer (heat pump)	urn:care2repair:category:34
114	68	Microwave /  Combi oven	urn:care2repair:category:35
201	69	Air pump	urn:care2repair:category:36
201	70	Alarm clock	urn:care2repair:category:37
201	71	Baby monitor	urn:care2repair:category:38
201	72	Battery	urn:care2repair:category:39
201	73	Battery charger	urn:care2repair:category:40
201	74	Bicycle battery	urn:care2repair:category:41
202	121	Electric pan	urn:care2repair:category:88
201	75	Charger	urn:care2repair:category:42
201	76	Clock	urn:care2repair:category:43
201	77	Cooking timer	urn:care2repair:category:44
201	78	Cool box	urn:care2repair:category:45
201	79	Digital photo frame	urn:care2repair:category:46
201	80	Dimmer	urn:care2repair:category:47
201	81	Doorbell	urn:care2repair:category:48
201	82	Electric blanket	urn:care2repair:category:49
201	83	Fan	urn:care2repair:category:50
201	84	Heating pad / heat cushion	urn:care2repair:category:51
201	85	Humidifier	urn:care2repair:category:52
201	86	Iron	urn:care2repair:category:53
201	87	Laminator	urn:care2repair:category:54
201	88	Multimeter	urn:care2repair:category:55
201	89	Pencil sharpener	urn:care2repair:category:56
201	90	Personal scale	urn:care2repair:category:57
201	91	Polisher	urn:care2repair:category:58
201	92	Pond pump	urn:care2repair:category:59
201	93	Power cabel	urn:care2repair:category:60
201	94	Power cable reel	urn:care2repair:category:61
201	95	Power extension	urn:care2repair:category:62
201	96	Power supply	urn:care2repair:category:63
201	97	Powerbank	urn:care2repair:category:64
201	98	Pruning shears / Garden shears	urn:care2repair:category:65
201	99	Stapler	urn:care2repair:category:66
201	100	Steam appliance (for textiles)	urn:care2repair:category:67
201	101	Steam iron / Steam ironing station	urn:care2repair:category:68
201	102	Thermostat	urn:care2repair:category:69
201	103	Time switch	urn:care2repair:category:70
201	104	Transformer	urn:care2repair:category:71
201	105	Travel alarm clock	urn:care2repair:category:72
201	106	Typewriter	urn:care2repair:category:73
201	107	Ultrasonic cleaner	urn:care2repair:category:74
201	108	Water pump	urn:care2repair:category:75
201	109	Weather station	urn:care2repair:category:76
201	110	Window wiper	urn:care2repair:category:77
201	111	Wrist watch	urn:care2repair:category:78
202	112	Air fryer	urn:care2repair:category:79
202	113	Blender	urn:care2repair:category:80
202	114	Bread maker	urn:care2repair:category:81
202	115	Chopper	urn:care2repair:category:82
202	116	Citrus press	urn:care2repair:category:83
202	117	Coffee grinder	urn:care2repair:category:84
202	118	Digital scale	urn:care2repair:category:85
202	119	Electric baking tray	urn:care2repair:category:86
202	120	Electric knife	urn:care2repair:category:87
202	122	Food processor	urn:care2repair:category:89
202	123	Fryer	urn:care2repair:category:90
202	124	Griddle	urn:care2repair:category:91
202	125	Grill	urn:care2repair:category:92
202	126	Grinding mill	urn:care2repair:category:93
202	127	Hand mixer	urn:care2repair:category:94
202	128	Hot plate	urn:care2repair:category:95
202	129	Ice cream maker	urn:care2repair:category:96
202	130	Juice extractor / Juicer	urn:care2repair:category:97
202	131	Kitchen scale	urn:care2repair:category:98
202	132	Meat cutter	urn:care2repair:category:99
202	133	Milk frother	urn:care2repair:category:100
202	134	Pepper mill / Pepper grinder	urn:care2repair:category:101
202	135	Pizza oven	urn:care2repair:category:102
202	136	Popcorn machine	urn:care2repair:category:103
202	137	Pressure cooker	urn:care2repair:category:104
202	138	Raclette	urn:care2repair:category:105
202	139	Rice cooker	urn:care2repair:category:106
202	140	Rollator	urn:care2repair:category:107
202	141	Slicer	urn:care2repair:category:108
202	142	Slow cooker	urn:care2repair:category:109
202	143	Smoothie maker	urn:care2repair:category:110
202	144	Soup maker	urn:care2repair:category:111
202	145	Stand mixer	urn:care2repair:category:112
202	146	Steamer	urn:care2repair:category:113
202	147	Stick mixer (immersion blender)	urn:care2repair:category:114
202	148	Table grill	urn:care2repair:category:115
202	149	Toaster	urn:care2repair:category:116
202	150	Vacuum sealer	urn:care2repair:category:117
202	151	Waffle iron	urn:care2repair:category:118
202	152	Yogurt machine	urn:care2repair:category:119
203	153	Drip coffee maker	urn:care2repair:category:120
203	154	Egg cooker	urn:care2repair:category:121
203	155	Espresso machine	urn:care2repair:category:122
203	156	Kettle	urn:care2repair:category:123
203	157	Percolator	urn:care2repair:category:124
203	158	Pod/Capsule machine	urn:care2repair:category:125
102	50	Dishwasher	urn:care2repair:category:17
203	159	Teamaker / teasmade	urn:care2repair:category:126
204	160	Carpet cleaner	urn:care2repair:category:127
204	161	Handheld vacuum cleaner	urn:care2repair:category:128
204	162	Robotic vacuum cleaner	urn:care2repair:category:129
204	163	Upright vacuum cleaner	urn:care2repair:category:130
204	164	Vacuum cleaner	urn:care2repair:category:131
204	165	Water vacuum cleaner	urn:care2repair:category:132
205	166	Beard trimmer	urn:care2repair:category:133
205	167	Clipper / trimmer	urn:care2repair:category:134
205	168	Curler set	urn:care2repair:category:135
205	169	Curling iron	urn:care2repair:category:136
205	170	Electric hairbrush	urn:care2repair:category:137
205	171	Electric toothbrush	urn:care2repair:category:138
205	172	Epilator	urn:care2repair:category:139
205	173	Foot massage machine	urn:care2repair:category:140
205	174	Footbath	urn:care2repair:category:141
205	175	Hair clippers	urn:care2repair:category:142
205	176	Hair dryer	urn:care2repair:category:143
205	177	Hair straightener	urn:care2repair:category:144
205	178	Hair styler	urn:care2repair:category:145
205	179	Make-up mirror	urn:care2repair:category:146
205	180	Massage equipment	urn:care2repair:category:147
205	181	Nail care	urn:care2repair:category:148
205	182	Oral shower	urn:care2repair:category:149
205	183	Pedicure appliance	urn:care2repair:category:150
205	184	Shaver	urn:care2repair:category:151
205	185	Toothbrush	urn:care2repair:category:152
205	186	Water flosser	urn:care2repair:category:153
301	187	Computer power supply	urn:care2repair:category:154
301	188	Extension cord	urn:care2repair:category:155
301	189	External hard drive	urn:care2repair:category:156
301	190	Hard disk drive	urn:care2repair:category:157
301	191	Keyboard (computer)	urn:care2repair:category:158
301	192	Mouse	urn:care2repair:category:159
301	193	PC accessory	urn:care2repair:category:160
301	194	PC cable	urn:care2repair:category:161
301	195	Router	urn:care2repair:category:162
301	196	Switch	urn:care2repair:category:163
301	197	Touchpad / trackpad	urn:care2repair:category:164
302	198	Desktop computer	urn:care2repair:category:165
303	199	E-reader / E-book reader	urn:care2repair:category:166
303	200	Laptop	urn:care2repair:category:167
303	201	Tablet	urn:care2repair:category:6
304	202	Printer	urn:care2repair:category:168
304	203	Printer / Copier	urn:care2repair:category:169
103	51	Boiler	urn:care2repair:category:18
103	52	Hob (ceramic / induction/ solid plate)	urn:care2repair:category:19
103	53	Oven	urn:care2repair:category:20
103	54	Range (combined stovetop and oven)	urn:care2repair:category:21
103	55	Stovetop	urn:care2repair:category:22
104	56	Washing machine / Combi dryer	urn:care2repair:category:23
105	57	Centrifuge	urn:care2repair:category:24
105	58	Wash dryer (non-heat pump)	urn:care2repair:category:25
106	59	Heater	urn:care2repair:category:26
106	60	Ventilator	urn:care2repair:category:27
108	61	Fridge / combi freezer	urn:care2repair:category:28
109	62	Freezer	urn:care2repair:category:29
304	204	Printer / Copier / Scanner	urn:care2repair:category:170
304	205	Printer / Copier / Scanner / Fax	urn:care2repair:category:171
305	206	Telephone (not mobile or smartphone)	urn:care2repair:category:172
306	207	Smart Phone / Pager	urn:care2repair:category:173
306	208	Mobile phone / Cell phone	urn:care2repair:category:174
401	209	Calculator	urn:care2repair:category:175
401	210	Earbuds	urn:care2repair:category:176
401	211	Headphones	urn:care2repair:category:177
401	212	Headset	urn:care2repair:category:178
401	213	Hearing aid	urn:care2repair:category:179
401	214	MP3 player	urn:care2repair:category:180
401	215	Remote control	urn:care2repair:category:181
401	216	Voice recorder	urn:care2repair:category:182
402	217	Alarm clock  / radio	urn:care2repair:category:183
402	218	Car radio	urn:care2repair:category:184
402	219	DAB radio	urn:care2repair:category:185
402	220	Navigation system	urn:care2repair:category:186
402	221	Portable audio	urn:care2repair:category:187
402	222	Portable cassette player	urn:care2repair:category:188
402	223	Portable radio	urn:care2repair:category:189
402	224	Portable radio / CD player	urn:care2repair:category:190
402	225	Portable radio / Tape recorder	urn:care2repair:category:191
403	226	Amplifier	urn:care2repair:category:192
403	227	Blu Ray Player	urn:care2repair:category:193
403	228	Cassette player	urn:care2repair:category:194
403	229	CD player	urn:care2repair:category:195
403	230	Electric guitar	urn:care2repair:category:196
403	231	Electric piano	urn:care2repair:category:197
403	232	Guitar pedal	urn:care2repair:category:198
403	233	Karaokeset	urn:care2repair:category:199
403	234	Keyboard (musical instrument)	urn:care2repair:category:200
403	235	Microphone	urn:care2repair:category:201
403	236	Mini stereoset	urn:care2repair:category:202
403	237	Radio / Cassette player	urn:care2repair:category:203
403	238	Radio / CD player	urn:care2repair:category:204
403	239	Radio / CD player / Cassette player	urn:care2repair:category:205
403	240	Receiver	urn:care2repair:category:206
403	241	Sound mixer	urn:care2repair:category:207
403	242	Stereoset (hi-fi set)	urn:care2repair:category:208
403	243	Tape recorder	urn:care2repair:category:209
403	244	Tuner	urn:care2repair:category:210
403	245	Turntable	urn:care2repair:category:211
404	246	Beamer	urn:care2repair:category:212
404	247	Decoder TV	urn:care2repair:category:213
404	248	DVD Cinema System	urn:care2repair:category:214
404	249	DVD player / recorder	urn:care2repair:category:215
404	250	Film projector	urn:care2repair:category:216
404	251	Home cinema	urn:care2repair:category:217
404	252	Set-top box	urn:care2repair:category:218
404	253	Slide projector	urn:care2repair:category:219
404	254	Video tape player / recorder	urn:care2repair:category:220
405	255	Bluetooth speaker	urn:care2repair:category:221
405	256	Soundbar	urn:care2repair:category:222
405	257	Speaker	urn:care2repair:category:223
406	258	Digital compact camera	urn:care2repair:category:224
406	259	Photo camera	urn:care2repair:category:225
406	260	Video camera	urn:care2repair:category:226
407	261	Tube Television	urn:care2repair:category:227
408	262	Flat Display Panel Television (LCD, LED, Plasma)	urn:care2repair:category:228
501	263	Small lighting equipment (excl. LED & incandescent)	urn:care2repair:category:229
502	264	Compact Fluorescent Lamp (CFL)	urn:care2repair:category:230
503	265	Straight Tube Fluorescent Lamp (LFL, TL)	urn:care2repair:category:231
505	266	LED Lamp	urn:care2repair:category:232
506	267	Bicycle light	urn:care2repair:category:233
506	268	Ceiling lamp	urn:care2repair:category:234
506	269	Christmas decoration	urn:care2repair:category:235
506	270	Decorative or safety lights	urn:care2repair:category:236
506	271	Desk lamp	urn:care2repair:category:237
506	272	Fairy lights	urn:care2repair:category:238
506	273	Floor lamp	urn:care2repair:category:239
506	274	Magnifier with light	urn:care2repair:category:240
506	275	Night light	urn:care2repair:category:241
506	276	Outdoor lamp	urn:care2repair:category:242
506	277	Reading light	urn:care2repair:category:243
506	278	Solar lamp	urn:care2repair:category:244
506	279	Table lamp	urn:care2repair:category:245
506	280	Torch	urn:care2repair:category:246
601	281	Air compressor	urn:care2repair:category:247
601	282	Angle grinder / Disc cutter	urn:care2repair:category:248
601	283	Bag sewing machine	urn:care2repair:category:249
601	284	Barometer	urn:care2repair:category:250
601	285	Beer tap	urn:care2repair:category:251
601	286	Belt sander	urn:care2repair:category:252
601	287	Cable reel	urn:care2repair:category:253
601	288	Camera, analog	urn:care2repair:category:254
601	289	Chainsaw	urn:care2repair:category:255
601	290	Circular saw	urn:care2repair:category:256
601	291	Cut off saw	urn:care2repair:category:257
601	329	Strimmer	urn:care2repair:category:295
601	330	Tacker	urn:care2repair:category:296
601	331	Water blaster / High-pressure cleaner	urn:care2repair:category:297
601	332	Window washer	urn:care2repair:category:298
701	333	Drone	urn:care2repair:category:299
701	334	Electric train	urn:care2repair:category:300
701	335	Game	urn:care2repair:category:301
701	336	Hoverboard	urn:care2repair:category:302
701	337	Music box (toy)	urn:care2repair:category:303
701	338	Racing track	urn:care2repair:category:304
701	339	Remote controlled car	urn:care2repair:category:305
701	340	Robot	urn:care2repair:category:306
701	341	Singing doll	urn:care2repair:category:307
701	342	Teddy bear	urn:care2repair:category:308
701	343	Toy	urn:care2repair:category:309
701	344	Toy piano	urn:care2repair:category:310
702	345	Game console	urn:care2repair:category:311
702	346	Playstation	urn:care2repair:category:312
702	347	Wii	urn:care2repair:category:313
703	348	Electric bicycle	urn:care2repair:category:314
801	349	Blood pressure monitor	urn:care2repair:category:315
801	350	Thermometer	urn:care2repair:category:316
901	351	Smoke detector	urn:care2repair:category:317
601	292	Cutting machine	urn:care2repair:category:258
601	293	Dremel tool	urn:care2repair:category:259
601	294	Drilling machine	urn:care2repair:category:260
601	295	Drying hood	urn:care2repair:category:261
601	296	Edge cutter	urn:care2repair:category:262
601	297	Electric bed	urn:care2repair:category:263
601	298	Extractor hood	urn:care2repair:category:264
601	299	Fitness machine	urn:care2repair:category:265
601	300	Fridge	urn:care2repair:category:266
601	301	Glue gun	urn:care2repair:category:267
601	302	Gourmet set	urn:care2repair:category:268
601	303	Grinding machine	urn:care2repair:category:269
601	304	Hammer drill	urn:care2repair:category:270
601	305	Hand drill	urn:care2repair:category:271
601	306	Hedge shear / hedge trimmer	urn:care2repair:category:272
601	307	Jigsaw	urn:care2repair:category:273
601	308	Lawnmower	urn:care2repair:category:274
601	309	Leaf blower	urn:care2repair:category:275
601	310	Lighter	urn:care2repair:category:276
601	311	Milling cutter	urn:care2repair:category:277
601	312	Mobility scooter	urn:care2repair:category:278
601	313	Mop machine	urn:care2repair:category:279
601	314	Multitool	urn:care2repair:category:280
601	315	Nail milling machine	urn:care2repair:category:281
601	316	Oil filled radiator (mobile)	urn:care2repair:category:282
601	317	Overlock machine	urn:care2repair:category:283
601	318	Paint burner	urn:care2repair:category:284
601	319	Saber saw / reciprocating saw	urn:care2repair:category:285
601	320	Sander	urn:care2repair:category:286
601	321	Sawing machine	urn:care2repair:category:287
601	322	Scarifier	urn:care2repair:category:288
601	323	Screwdriver / Drilling machine	urn:care2repair:category:289
601	324	Sewing machine	urn:care2repair:category:290
601	325	Shredder	urn:care2repair:category:291
601	326	Soldering iron	urn:care2repair:category:292
601	327	Steam cleaner	urn:care2repair:category:293
601	328	Straight grinder	urn:care2repair:category:294
\.


--
-- TOC entry 5077 (class 0 OID 143081)
-- Dependencies: 241
-- Data for Name: media_asset; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.media_asset (created_at, id, caption, checksum, media_type, storage_uri) FROM stdin;
\.


--
-- TOC entry 5078 (class 0 OID 143089)
-- Dependencies: 242
-- Data for Name: organization; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.organization (record_version, id, code, display_name, email_domain, managed_id, status) FROM stdin;
1	1	Saxion	Saxion University of Applied Science	saxion.nl	mid-saxion	ACTIVE
0	2	Recas	Reconditioning Assistant Service	recas.nl	e89b071c-b75f-4336-b9a2-25b3d2de7fce	ACTIVE
\.


--
-- TOC entry 5079 (class 0 OID 143101)
-- Dependencies: 243
-- Data for Name: rule; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.rule (global, record_version, created_at, created_by, device_family_id, id, modified_at, modified_by, organization_id, description, display_name, metadata, rule_key, rule_type, schema_version) FROM stdin;
t	1	2026-11-20 09:49:59.38834+01	1	\N	1	2026-11-20 09:49:59.38834+01	1	\N	\N	Is the power cable, plug, or battery connector damaged?	{"risk_action": "LOCK_JOB"}	power_cable	SAFETY_GATE	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	2	2026-11-20 09:49:59.38834+01	1	\N	\N	Are there signs of burning, melting, or strong burnt smell?	{"risk_action": "LOCK_JOB"}	burnt_smell	SAFETY_GATE	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	3	2026-11-20 09:49:59.38834+01	1	\N	\N	Is the battery swollen, leaking, or cracked?	{"risk_action": "LOCK_JOB"}	leaking_battery	SAFETY_GATE	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	4	2026-11-20 09:49:59.38834+01	1	\N	\N	Is liquid visible inside the dust compartment or motor area?	{"risk_action": "LOCK_JOB"}	liquid_inside	SAFETY_GATE	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	5	2026-11-20 09:49:59.38834+01	1	\N	Instructions for housing inspection	Housing (Cracks/Seams)	{"photo_required": true}	housing	INSPECTION_POINT	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	6	2026-11-20 09:49:59.38834+01	1	\N	Instructions for wheels inspection	Wheels (Rotation)	{"photo_required": true}	wheels	INSPECTION_POINT	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	\N	7	2026-11-20 09:49:59.38834+01	1	\N	Instructions for buttons inspection	Buttons / Switch	{"photo_required": true}	buttons	INSPECTION_POINT	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	204	8	2026-11-20 09:49:59.38834+01	1	\N	Instructions for hose inspection	Hose / Nozzle (Tears/Blockages)	{"photo_required": true}	hose	INSPECTION_POINT	1.0.0
t	1	2026-11-20 09:49:59.38834+01	1	204	9	2026-11-20 09:49:59.38834+01	1	\N	Details on cleaning	Clean dust container	\N	clean_container	APPROVED_ACTION	\N
t	1	2026-11-20 09:49:59.38834+01	1	204	10	2026-11-20 09:49:59.38834+01	1	\N	Details on clearing blockages	Clear hose and nozzle blockages	\N	clear_blockage	APPROVED_ACTION	\N
t	1	2026-11-20 09:49:59.38834+01	1	204	11	2026-11-20 09:49:59.38834+01	1	\N	Details on filter replacement	Replace filter (pre-approved type only)	\N	replace_filter	APPROVED_ACTION	\N
t	1	2026-11-20 09:49:59.38834+01	1	204	12	2026-11-20 09:49:59.38834+01	1	\N	Details on brush cleaning	Remove wrapped debris from brush roll (manual)	\N	clean_brush	APPROVED_ACTION	\N
f	1	2026-11-20 09:49:59.415517+01	1	\N	13	2026-11-20 09:49:59.415517+01	1	1	\N	Validate and Photo Serial Number Tag	{"photo_required": true}	serial_number	INSPECTION_POINT	1.0.0
\.


--
-- TOC entry 5080 (class 0 OID 143109)
-- Dependencies: 244
-- Data for Name: rule_media_reference; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.rule_media_reference (media_asset_id, rule_id, usage_role) FROM stdin;
\.


--
-- TOC entry 5081 (class 0 OID 143114)
-- Dependencies: 245
-- Data for Name: user_role; Type: TABLE DATA; Schema: public; Owner: ra
--

COPY public.user_role (user_id, role_name) FROM stdin;
\.


--
-- TOC entry 5087 (class 0 OID 0)
-- Dependencies: 219
-- Name: approval_rule_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.approval_rule_id_seq', 1, false);


--
-- TOC entry 5088 (class 0 OID 0)
-- Dependencies: 220
-- Name: configuration_change_log_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.configuration_change_log_id_seq', 1, false);


--
-- TOC entry 5089 (class 0 OID 0)
-- Dependencies: 221
-- Name: configuration_section_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.configuration_section_id_seq', 1, false);


--
-- TOC entry 5090 (class 0 OID 0)
-- Dependencies: 222
-- Name: configuration_set_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.configuration_set_id_seq', 1, false);


--
-- TOC entry 5091 (class 0 OID 0)
-- Dependencies: 223
-- Name: configuration_version_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.configuration_version_id_seq', 1, false);


--
-- TOC entry 5092 (class 0 OID 0)
-- Dependencies: 224
-- Name: device_type_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.device_type_id_seq', 351, true);


--
-- TOC entry 5093 (class 0 OID 0)
-- Dependencies: 225
-- Name: media_asset_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.media_asset_id_seq', 1, false);


--
-- TOC entry 5094 (class 0 OID 0)
-- Dependencies: 226
-- Name: organization_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.organization_id_seq', 2, true);


--
-- TOC entry 5095 (class 0 OID 0)
-- Dependencies: 227
-- Name: rule_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.rule_id_seq', 1, false);


--
-- TOC entry 5096 (class 0 OID 0)
-- Dependencies: 228
-- Name: user_id_seq; Type: SEQUENCE SET; Schema: public; Owner: ra
--

SELECT pg_catalog.setval('public.user_id_seq', 2, true);


--
-- TOC entry 4829 (class 2606 OID 142994)
-- Name: app_user app_user_email_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT app_user_email_key UNIQUE (email);


--
-- TOC entry 4831 (class 2606 OID 142992)
-- Name: app_user app_user_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT app_user_pkey PRIMARY KEY (id);


--
-- TOC entry 4835 (class 2606 OID 143004)
-- Name: approval_rule approval_rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.approval_rule
    ADD CONSTRAINT approval_rule_pkey PRIMARY KEY (id);


--
-- TOC entry 4837 (class 2606 OID 143012)
-- Name: config_section_definition config_section_definition_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT config_section_definition_pkey PRIMARY KEY (section_key);


--
-- TOC entry 4839 (class 2606 OID 143017)
-- Name: config_section_rule config_section_rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT config_section_rule_pkey PRIMARY KEY (configuration_section_id, rule_id);


--
-- TOC entry 4841 (class 2606 OID 143026)
-- Name: configuration_change_log configuration_change_log_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT configuration_change_log_pkey PRIMARY KEY (id);


--
-- TOC entry 4843 (class 2606 OID 143033)
-- Name: configuration_media_reference configuration_media_reference_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT configuration_media_reference_pkey PRIMARY KEY (configuration_version_id, media_asset_id);


--
-- TOC entry 4845 (class 2606 OID 143040)
-- Name: configuration_payload configuration_payload_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT configuration_payload_pkey PRIMARY KEY (configuration_version_id);


--
-- TOC entry 4847 (class 2606 OID 143048)
-- Name: configuration_section configuration_section_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT configuration_section_pkey PRIMARY KEY (id);


--
-- TOC entry 4849 (class 2606 OID 143058)
-- Name: configuration_set configuration_set_device_type_id_organization_id_scope_type_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT configuration_set_device_type_id_organization_id_scope_type_key UNIQUE (device_type_id, organization_id, scope_type);


--
-- TOC entry 4851 (class 2606 OID 143056)
-- Name: configuration_set configuration_set_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT configuration_set_pkey PRIMARY KEY (id);


--
-- TOC entry 4853 (class 2606 OID 143068)
-- Name: configuration_version configuration_version_configuration_set_id_version_number_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT configuration_version_configuration_set_id_version_number_key UNIQUE (configuration_set_id, version_number);


--
-- TOC entry 4855 (class 2606 OID 143066)
-- Name: configuration_version configuration_version_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT configuration_version_pkey PRIMARY KEY (id);


--
-- TOC entry 4859 (class 2606 OID 143080)
-- Name: device_type cs_device_type_unique; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT cs_device_type_unique UNIQUE (service_hub_urn);


--
-- TOC entry 4857 (class 2606 OID 143073)
-- Name: device_family device_family_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_family
    ADD CONSTRAINT device_family_pkey PRIMARY KEY (id);


--
-- TOC entry 4861 (class 2606 OID 143078)
-- Name: device_type device_type_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT device_type_pkey PRIMARY KEY (id);


--
-- TOC entry 4863 (class 2606 OID 143088)
-- Name: media_asset media_asset_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.media_asset
    ADD CONSTRAINT media_asset_pkey PRIMARY KEY (id);


--
-- TOC entry 4865 (class 2606 OID 143098)
-- Name: organization organization_code_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_code_key UNIQUE (code);


--
-- TOC entry 4867 (class 2606 OID 143100)
-- Name: organization organization_email_domain_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_email_domain_key UNIQUE (email_domain);


--
-- TOC entry 4869 (class 2606 OID 143096)
-- Name: organization organization_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_pkey PRIMARY KEY (id);


--
-- TOC entry 4873 (class 2606 OID 143113)
-- Name: rule_media_reference rule_media_reference_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT rule_media_reference_pkey PRIMARY KEY (media_asset_id, rule_id);


--
-- TOC entry 4871 (class 2606 OID 143108)
-- Name: rule rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT rule_pkey PRIMARY KEY (id);


--
-- TOC entry 4833 (class 2606 OID 142996)
-- Name: app_user unique_issuer_subject; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT unique_issuer_subject UNIQUE (issuer, subject);


--
-- TOC entry 4876 (class 2606 OID 143127)
-- Name: config_section_definition created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4887 (class 2606 OID 143182)
-- Name: configuration_payload created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4890 (class 2606 OID 143197)
-- Name: configuration_section created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4894 (class 2606 OID 143217)
-- Name: configuration_set created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4898 (class 2606 OID 143242)
-- Name: configuration_version created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4903 (class 2606 OID 143262)
-- Name: rule created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4902 (class 2606 OID 143257)
-- Name: device_type device_type_family_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT device_type_family_fk FOREIGN KEY (device_family) REFERENCES public.device_family(id);


--
-- TOC entry 4875 (class 2606 OID 143122)
-- Name: approval_rule fk_approval_rule_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.approval_rule
    ADD CONSTRAINT fk_approval_rule_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4881 (class 2606 OID 143152)
-- Name: configuration_change_log fk_config_changelog_user; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT fk_config_changelog_user FOREIGN KEY (changed_by_user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4882 (class 2606 OID 143157)
-- Name: configuration_change_log fk_config_changelog_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT fk_config_changelog_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4883 (class 2606 OID 143167)
-- Name: configuration_media_reference fk_config_media_asset; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_asset FOREIGN KEY (media_asset_id) REFERENCES public.media_asset(id);


--
-- TOC entry 4884 (class 2606 OID 143172)
-- Name: configuration_media_reference fk_config_media_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4885 (class 2606 OID 143177)
-- Name: configuration_media_reference fk_config_media_section_def; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_section_def FOREIGN KEY (section_definition) REFERENCES public.config_section_definition(section_key);


--
-- TOC entry 4886 (class 2606 OID 143162)
-- Name: configuration_media_reference fk_config_media_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4888 (class 2606 OID 143192)
-- Name: configuration_payload fk_config_payload_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT fk_config_payload_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4891 (class 2606 OID 143212)
-- Name: configuration_section fk_config_section_definition; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT fk_config_section_definition FOREIGN KEY (section_definition) REFERENCES public.config_section_definition(section_key);


--
-- TOC entry 4892 (class 2606 OID 143207)
-- Name: configuration_section fk_config_section_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT fk_config_section_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4895 (class 2606 OID 143227)
-- Name: configuration_set fk_config_set_device_type; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT fk_config_set_device_type FOREIGN KEY (device_type_id) REFERENCES public.device_type(id);


--
-- TOC entry 4877 (class 2606 OID 143137)
-- Name: config_section_definition fk_config_set_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT fk_config_set_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4896 (class 2606 OID 143232)
-- Name: configuration_set fk_config_set_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT fk_config_set_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4899 (class 2606 OID 143237)
-- Name: configuration_version fk_config_version_approver; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT fk_config_version_approver FOREIGN KEY (approved_by_user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4900 (class 2606 OID 143252)
-- Name: configuration_version fk_config_version_set; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT fk_config_version_set FOREIGN KEY (configuration_set_id) REFERENCES public.configuration_set(id);


--
-- TOC entry 4879 (class 2606 OID 143147)
-- Name: config_section_rule fk_cs_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT fk_cs_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4880 (class 2606 OID 143142)
-- Name: config_section_rule fk_cs_rule_section; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT fk_cs_rule_section FOREIGN KEY (configuration_section_id) REFERENCES public.configuration_section(id);


--
-- TOC entry 4904 (class 2606 OID 143272)
-- Name: rule fk_rule_device_family; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT fk_rule_device_family FOREIGN KEY (device_family_id) REFERENCES public.device_family(id);


--
-- TOC entry 4907 (class 2606 OID 143282)
-- Name: rule_media_reference fk_rule_media_asset; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT fk_rule_media_asset FOREIGN KEY (media_asset_id) REFERENCES public.media_asset(id);


--
-- TOC entry 4908 (class 2606 OID 143287)
-- Name: rule_media_reference fk_rule_media_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT fk_rule_media_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4905 (class 2606 OID 143277)
-- Name: rule fk_rule_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT fk_rule_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4874 (class 2606 OID 143117)
-- Name: app_user fk_user_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT fk_user_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4909 (class 2606 OID 143292)
-- Name: user_role fk_user_role_user; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4878 (class 2606 OID 143132)
-- Name: config_section_definition modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4889 (class 2606 OID 143187)
-- Name: configuration_payload modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4893 (class 2606 OID 143202)
-- Name: configuration_section modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4897 (class 2606 OID 143222)
-- Name: configuration_set modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4901 (class 2606 OID 143247)
-- Name: configuration_version modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4906 (class 2606 OID 143267)
-- Name: rule modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


-- Completed on 2026-11-22 23:08:46

--
-- PostgreSQL database dump complete
--

\unrestrict 1dpLpu0kJWDtykgneV6qdBkvmLx0j3dkoS31gd3AR6DgO95KnIeiIYqdvDl4Mrf

