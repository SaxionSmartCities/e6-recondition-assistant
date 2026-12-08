--
-- PostgreSQL database dump
--

-- Dumped from database version 17.10
-- Dumped by pg_dump version 17.10

-- Started on 2026-11-28 19:54:44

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

--
-- TOC entry 7 (class 2615 OID 143346)
-- Name: public; Type: SCHEMA; Schema: -; Owner: ra
--

-- *not* creating schema, since initdb creates it


ALTER SCHEMA public OWNER TO ra;

--
-- TOC entry 5139 (class 0 OID 0)
-- Dependencies: 7
-- Name: SCHEMA public; Type: COMMENT; Schema: -; Owner: ra
--

COMMENT ON SCHEMA public IS '';


--
-- TOC entry 255 (class 1255 OID 146247)
-- Name: reject_configuration_payload_mutation(); Type: FUNCTION; Schema: public; Owner: ra
--

CREATE FUNCTION public.reject_configuration_payload_mutation() RETURNS trigger
    LANGUAGE plpgsql
AS $$
begin
    raise exception 'configuration_payload rows are immutable';
end;
$$;


ALTER FUNCTION public.reject_configuration_payload_mutation() OWNER TO ra;

--
-- TOC entry 256 (class 1255 OID 146524)
-- Name: reject_job_audit_event_mutation(); Type: FUNCTION; Schema: public; Owner: ra
--

CREATE FUNCTION public.reject_job_audit_event_mutation() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'job audit events are immutable';
END;
$$;


ALTER FUNCTION public.reject_job_audit_event_mutation() OWNER TO ra;

SET default_tablespace = '';

SET default_table_access_method = heap;

CREATE SEQUENCE public.file_descriptor_seq
    START WITH 50
    INCREMENT BY 1;

ALTER SEQUENCE public.file_descriptor_seq OWNER TO ra;

CREATE TABLE public.file_descriptor (
    id bigint NOT NULL PRIMARY KEY,
    version integer,
    owned_by bigint NOT NULL,
    index_key character varying(4),
    filename character varying(160) NOT NULL,
    title character varying(128),
    mime_type character varying(128),
    file_size integer NOT NULL,
    charset character varying(32),
    checksum character varying(32),
    width integer,
    height integer,
    system_file boolean NOT NULL,
    temp_file boolean NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    modified_at timestamp(6) with time zone,
    created_by bigint NOT NULL,
    modified_by bigint,
    CONSTRAINT indexed_file_unique_cs UNIQUE (index_key, filename)
);

ALTER TABLE public.file_descriptor OWNER TO ra;

--
-- TOC entry 231 (class 1259 OID 146188)
-- Name: app_user; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.app_user (
                                 id bigint NOT NULL,
                                 display_name character varying(255),
                                 email character varying(255) NOT NULL,
                                 issuer character varying(255) NOT NULL,
                                 latest_accepted_iat bigint,
                                 status character varying(255) NOT NULL,
                                 subject character varying(255) NOT NULL,
                                 organization_id bigint NOT NULL,
                                 CONSTRAINT app_user_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DISABLED'::character varying])::text[])))
);


ALTER TABLE public.app_user OWNER TO ra;

--
-- TOC entry 232 (class 1259 OID 146200)
-- Name: approval_rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.approval_rule (
                                      id bigint NOT NULL,
                                      created_at timestamp with time zone DEFAULT now(),
                                      min_approver_role character varying(255) NOT NULL,
                                      requires_second_approval boolean,
                                      scope_type character varying(255) NOT NULL,
                                      record_version integer NOT NULL,
                                      organization_id bigint
);


ALTER TABLE public.approval_rule OWNER TO ra;

--
-- TOC entry 220 (class 1259 OID 146177)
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
-- TOC entry 233 (class 1259 OID 146208)
-- Name: config_section_definition; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.config_section_definition (
                                                  section_key character varying(255) NOT NULL,
                                                  created_at timestamp(6) with time zone NOT NULL,
                                                  modified_at timestamp(6) with time zone,
                                                  display_name character varying(255) NOT NULL,
                                                  phase_type character varying(255) NOT NULL,
                                                  record_version integer NOT NULL,
                                                  created_by bigint NOT NULL,
                                                  modified_by bigint,
                                                  organization_id bigint,
                                                  CONSTRAINT config_section_definition_phase_type_check CHECK (((phase_type)::text = ANY ((ARRAY['SAFETY_CHECK'::character varying, 'INSPECTION'::character varying, 'ACTION'::character varying])::text[])))
);


ALTER TABLE public.config_section_definition OWNER TO ra;

--
-- TOC entry 234 (class 1259 OID 146216)
-- Name: config_section_rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.config_section_rule (
                                            sort_order integer,
                                            configuration_section_id bigint NOT NULL,
                                            rule_id bigint NOT NULL,
                                            score_weight numeric
);


ALTER TABLE public.config_section_rule OWNER TO ra;

--
-- TOC entry 235 (class 1259 OID 146221)
-- Name: configuration_change_log; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_change_log (
                                                 id bigint NOT NULL,
                                                 action_type character varying(255) NOT NULL,
                                                 changed_at timestamp with time zone DEFAULT now(),
                                                 details_json jsonb,
                                                 record_version integer NOT NULL,
                                                 changed_by_user_id bigint,
                                                 configuration_version_id bigint NOT NULL,
                                                 CONSTRAINT configuration_change_log_action_type_check CHECK (((action_type)::text = ANY ((ARRAY['CREATE'::character varying, 'SUBMIT'::character varying, 'APPROVE'::character varying, 'PUBLISH'::character varying, 'RETIRE'::character varying, 'UPDATE'::character varying])::text[])))
);


ALTER TABLE public.configuration_change_log OWNER TO ra;

--
-- TOC entry 221 (class 1259 OID 146178)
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
-- TOC entry 236 (class 1259 OID 146230)
-- Name: configuration_media_reference; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_media_reference (
                                                      usage_role character varying(255) NOT NULL,
                                                      configuration_version_id bigint NOT NULL,
                                                      media_asset_id bigint NOT NULL,
                                                      rule_id bigint,
                                                      section_definition character varying(255) NOT NULL
);


ALTER TABLE public.configuration_media_reference OWNER TO ra;

--
-- TOC entry 237 (class 1259 OID 146237)
-- Name: configuration_payload; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_payload (
                                              id bigint NOT NULL,
                                              created_at timestamp(6) with time zone NOT NULL,
                                              modified_at timestamp(6) with time zone,
                                              checksum character varying(255) NOT NULL,
                                              payload character varying(1048576) NOT NULL,
                                              schema_version character varying(255) NOT NULL,
                                              record_version integer NOT NULL,
                                              created_by bigint NOT NULL,
                                              modified_by bigint
);


ALTER TABLE public.configuration_payload OWNER TO ra;

--
-- TOC entry 222 (class 1259 OID 146179)
-- Name: configuration_payload_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.configuration_payload_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.configuration_payload_id_seq OWNER TO ra;

--
-- TOC entry 5141 (class 0 OID 0)
-- Dependencies: 222
-- Name: configuration_payload_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: ra
--

ALTER SEQUENCE public.configuration_payload_id_seq OWNED BY public.configuration_payload.id;


--
-- TOC entry 238 (class 1259 OID 146249)
-- Name: configuration_section; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_section (
                                              id bigint NOT NULL,
                                              created_at timestamp(6) with time zone NOT NULL,
                                              modified_at timestamp(6) with time zone,
                                              override_mode character varying(255) NOT NULL,
                                              required boolean,
                                              sort_order integer,
                                              record_version integer NOT NULL,
                                              created_by bigint NOT NULL,
                                              modified_by bigint,
                                              configuration_version_id bigint NOT NULL,
                                              section_definition character varying(255) NOT NULL,
                                              score_lower_cutoff numeric,
                                              score_upper_cutoff numeric,
                                              scrap_on_all_scored_rules_fail boolean,
                                              CONSTRAINT configuration_section_override_mode_check CHECK (((override_mode)::text = ANY ((ARRAY['INHERIT'::character varying, 'REPLACE'::character varying, 'MERGE'::character varying, 'APPEND'::character varying, 'LOCKED'::character varying])::text[])))
);


ALTER TABLE public.configuration_section OWNER TO ra;

--
-- TOC entry 223 (class 1259 OID 146180)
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
-- TOC entry 239 (class 1259 OID 146257)
-- Name: configuration_set; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_set (
                                          id bigint NOT NULL,
                                          created_at timestamp(6) with time zone NOT NULL,
                                          modified_at timestamp(6) with time zone,
                                          display_name character varying(255) NOT NULL,
                                          scope_type character varying(255) NOT NULL,
                                          created_by bigint NOT NULL,
                                          modified_by bigint,
                                          device_type_id bigint,
                                          organization_id bigint,
                                          record_version bigint DEFAULT 0 NOT NULL,
                                          device_family_id bigint,
                                          CONSTRAINT ck_config_set_target CHECK (((device_type_id IS NOT NULL) <> (device_family_id IS NOT NULL))),
                                          CONSTRAINT configuration_set_scope_type_check CHECK (((scope_type)::text = ANY ((ARRAY['GLOBAL'::character varying, 'ORGANIZATION'::character varying, 'SITE'::character varying])::text[])))
);


ALTER TABLE public.configuration_set OWNER TO ra;

CREATE UNIQUE INDEX uq_configuration_set_organization_family
    ON public.configuration_set (organization_id, device_family_id)
    WHERE organization_id IS NOT NULL AND device_family_id IS NOT NULL;

--
-- TOC entry 224 (class 1259 OID 146181)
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
-- TOC entry 240 (class 1259 OID 146267)
-- Name: configuration_version; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.configuration_version (
                                              id bigint NOT NULL,
                                              approved_at timestamp(6) with time zone,
                                              created_at timestamp(6) with time zone NOT NULL,
                                              modified_at timestamp(6) with time zone,
                                              change_summary character varying(255),
                                              effective_from timestamp(6) with time zone,
                                              effective_to timestamp(6) with time zone,
                                              metadata jsonb,
                                              published_at timestamp(6) with time zone,
                                              schema_version character varying(255),
                                              status character varying(255) NOT NULL,
                                              record_version integer NOT NULL,
                                              version_number integer NOT NULL,
                                              approved_by_user_id bigint,
                                              created_by bigint NOT NULL,
                                              modified_by bigint,
                                              configuration_set_id bigint NOT NULL,
                                              intake_photo_required boolean,
                                              final_photo_required boolean,
                                              family_only_start boolean DEFAULT true NOT NULL,
                                              type_uses_family boolean DEFAULT true NOT NULL,
                                              CONSTRAINT configuration_version_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PENDING_APPROVAL'::character varying, 'APPROVED'::character varying, 'PUBLISHED'::character varying, 'RETIRED'::character varying])::text[])))
);


ALTER TABLE public.configuration_version OWNER TO ra;

--
-- TOC entry 225 (class 1259 OID 146182)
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
-- TOC entry 241 (class 1259 OID 146277)
-- Name: device_family; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.device_family (
                                      id bigint NOT NULL,
                                      weee_10 character varying(255),
                                      weee_6 character varying(255),
                                      display_name character varying(255),
                                      explanation character varying(255),
                                      standard boolean
);


ALTER TABLE public.device_family OWNER TO ra;

--
-- TOC entry 242 (class 1259 OID 146284)
-- Name: device_type; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.device_type (
                                    id bigint NOT NULL,
                                    display_name character varying(255),
                                    service_hub_urn character varying(255),
                                    device_family bigint NOT NULL
);


ALTER TABLE public.device_type OWNER TO ra;

--
-- TOC entry 226 (class 1259 OID 146183)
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
-- TOC entry 248 (class 1259 OID 146510)
-- Name: job_audit_event; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.job_audit_event (
                                        job_id bigint NOT NULL,
                                        event_id character varying(255) NOT NULL,
                                        organization_id bigint NOT NULL,
                                        event_type character varying(100) NOT NULL,
                                        detail text NOT NULL,
                                        actor_issuer character varying(512) NOT NULL,
                                        actor_subject character varying(255) NOT NULL,
                                        recorded_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


ALTER TABLE public.job_audit_event OWNER TO ra;

--
-- TOC entry 249 (class 1259 OID 146526)
-- Name: job_evidence; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.job_evidence (
                                     evidence_id character varying(36) NOT NULL,
                                     job_id bigint NOT NULL,
                                     organization_id bigint NOT NULL,
                                     created_by bigint NOT NULL,
                                     content_type character varying(32) NOT NULL,
                                     content_sha256 character varying(64) NOT NULL,
                                     content_bytes bytea NOT NULL,
                                     created_at timestamp with time zone DEFAULT now() NOT NULL
);


ALTER TABLE public.job_evidence OWNER TO ra;

--
-- TOC entry 243 (class 1259 OID 146293)
-- Name: media_asset; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.media_asset (
                                    id bigint NOT NULL,
                                    caption character varying(255),
                                    checksum character varying(255),
                                    created_at timestamp with time zone DEFAULT now(),
                                    media_type character varying(255) NOT NULL,
                                    storage_uri character varying(255) NOT NULL
);


ALTER TABLE public.media_asset OWNER TO ra;

--
-- TOC entry 227 (class 1259 OID 146184)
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
-- TOC entry 244 (class 1259 OID 146301)
-- Name: organization; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.organization (
                                     id bigint NOT NULL,
                                     code character varying(255) NOT NULL,
                                     display_name character varying(255) NOT NULL,
                                     email_domain character varying(255) NOT NULL,
                                     managed_id character varying(255) NOT NULL,
                                     status character varying(255) NOT NULL,
                                     record_version integer NOT NULL,
                                     CONSTRAINT organization_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


ALTER TABLE public.organization OWNER TO ra;

--
-- TOC entry 228 (class 1259 OID 146185)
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
-- TOC entry 251 (class 1259 OID 146546)
-- Name: risk_characteristic; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.risk_characteristic (
                                            id bigint NOT NULL,
                                            code character varying(32) NOT NULL,
                                            characteristic character varying(255) NOT NULL,
                                            potential_hazard character varying(255),
                                            example character varying(255)
);


ALTER TABLE public.risk_characteristic OWNER TO ra;

--
-- TOC entry 252 (class 1259 OID 146555)
-- Name: risk_characteristic_device_family; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.risk_characteristic_device_family (
                                                          device_family_id bigint NOT NULL,
                                                          risk_characteristic_id bigint NOT NULL
);


ALTER TABLE public.risk_characteristic_device_family OWNER TO ra;

--
-- TOC entry 253 (class 1259 OID 146570)
-- Name: risk_characteristic_device_type; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.risk_characteristic_device_type (
                                                        device_type_id bigint NOT NULL,
                                                        risk_characteristic_id bigint NOT NULL,
                                                        override_action character varying(7) NOT NULL,
                                                        CONSTRAINT risk_characteristic_device_type_override_action_check CHECK (((override_action)::text = ANY ((ARRAY['INCLUDE'::character varying, 'EXCLUDE'::character varying])::text[])))
);


ALTER TABLE public.risk_characteristic_device_type OWNER TO ra;

--
-- TOC entry 250 (class 1259 OID 146545)
-- Name: risk_characteristic_id_seq; Type: SEQUENCE; Schema: public; Owner: ra
--

CREATE SEQUENCE public.risk_characteristic_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.risk_characteristic_id_seq OWNER TO ra;

--
-- TOC entry 245 (class 1259 OID 146313)
-- Name: rule; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.rule (
                             id bigint NOT NULL,
                             created_at timestamp(6) with time zone NOT NULL,
                             modified_at timestamp(6) with time zone,
                             description character varying(255),
                             display_name character varying(255) NOT NULL,
                             global boolean,
                             rule_key character varying(255) NOT NULL,
                             rule_type character varying(255) NOT NULL,
                             record_version integer NOT NULL,
                             created_by bigint NOT NULL,
                             modified_by bigint,
                             device_family_id bigint,
                             organization_id bigint,
                             photo_required boolean DEFAULT false NOT NULL,
                             risk_characteristic_id bigint,
                             lock_job_on_unacceptable_outcome boolean DEFAULT false NOT NULL,
                             safety_related boolean DEFAULT false NOT NULL,
                             fixable boolean,
                             corrective_action text,
                             locked_outcome_message text,
                             hazardous_answer varchar,
                             safety_priority varchar,
                             scrap_on_failure boolean DEFAULT false NOT NULL,
                             handling_instructions text,
                             CONSTRAINT rule_rule_type_check CHECK (((rule_type)::text = ANY ((ARRAY['SAFETY_GATE'::character varying, 'INSPECTION_POINT'::character varying, 'APPROVED_ACTION'::character varying])::text[])))
);


ALTER TABLE public.rule OWNER TO ra;

--
-- TOC entry 229 (class 1259 OID 146186)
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
-- TOC entry 246 (class 1259 OID 146321)
-- Name: rule_media_reference; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.rule_media_reference (
                                             usage_role character varying(255) NOT NULL,
                                             media_asset_id bigint NOT NULL,
                                             rule_id bigint NOT NULL
);


ALTER TABLE public.rule_media_reference OWNER TO ra;

--
-- TOC entry 230 (class 1259 OID 146187)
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
-- TOC entry 247 (class 1259 OID 146326)
-- Name: user_role; Type: TABLE; Schema: public; Owner: ra
--

CREATE TABLE public.user_role (
                                  user_id bigint NOT NULL,
                                  role_name character varying(255)
);


ALTER TABLE public.user_role OWNER TO ra;

--
-- TOC entry 4852 (class 2604 OID 146240)
-- Name: configuration_payload id; Type: DEFAULT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload ALTER COLUMN id SET DEFAULT nextval('public.configuration_payload_id_seq'::regclass);


--
-- TOC entry 4873 (class 2606 OID 146195)
-- Name: app_user app_user_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT app_user_pkey PRIMARY KEY (id);


--
-- TOC entry 4879 (class 2606 OID 146207)
-- Name: approval_rule approval_rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.approval_rule
    ADD CONSTRAINT approval_rule_pkey PRIMARY KEY (id);


--
-- TOC entry 4881 (class 2606 OID 146215)
-- Name: config_section_definition config_section_definition_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT config_section_definition_pkey PRIMARY KEY (section_key);


--
-- TOC entry 4883 (class 2606 OID 146220)
-- Name: config_section_rule config_section_rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT config_section_rule_pkey PRIMARY KEY (configuration_section_id, rule_id);


--
-- TOC entry 4885 (class 2606 OID 146229)
-- Name: configuration_change_log configuration_change_log_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT configuration_change_log_pkey PRIMARY KEY (id);


--
-- TOC entry 4887 (class 2606 OID 146236)
-- Name: configuration_media_reference configuration_media_reference_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT configuration_media_reference_pkey PRIMARY KEY (configuration_version_id, media_asset_id);


--
-- TOC entry 4889 (class 2606 OID 146246)
-- Name: configuration_payload configuration_payload_checksum_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT configuration_payload_checksum_key UNIQUE (checksum);


--
-- TOC entry 4891 (class 2606 OID 146244)
-- Name: configuration_payload configuration_payload_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT configuration_payload_pkey PRIMARY KEY (id);


--
-- TOC entry 4893 (class 2606 OID 146256)
-- Name: configuration_section configuration_section_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT configuration_section_pkey PRIMARY KEY (id);


--
-- TOC entry 4895 (class 2606 OID 146266)
-- Name: configuration_set configuration_set_device_type_id_organization_id_scope_type_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT configuration_set_device_type_id_organization_id_scope_type_key UNIQUE (device_type_id, organization_id, scope_type);




--
-- TOC entry 4897 (class 2606 OID 146264)
-- Name: configuration_set configuration_set_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT configuration_set_pkey PRIMARY KEY (id);


--
-- TOC entry 4902 (class 2606 OID 146276)
-- Name: configuration_version configuration_version_configuration_set_id_version_number_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT configuration_version_configuration_set_id_version_number_key UNIQUE (configuration_set_id, version_number);


--
-- TOC entry 4904 (class 2606 OID 146274)
-- Name: configuration_version configuration_version_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT configuration_version_pkey PRIMARY KEY (id);


--
-- TOC entry 4908 (class 2606 OID 146292)
-- Name: device_type cs_device_type_unique; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT cs_device_type_unique UNIQUE (service_hub_urn);


--
-- TOC entry 4906 (class 2606 OID 146283)
-- Name: device_family device_family_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_family
    ADD CONSTRAINT device_family_pkey PRIMARY KEY (id);


--
-- TOC entry 4910 (class 2606 OID 146290)
-- Name: device_type device_type_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT device_type_pkey PRIMARY KEY (id);



--
-- TOC entry 4927 (class 2606 OID 146517)
-- Name: job_audit_event job_audit_event_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.job_audit_event
    ADD CONSTRAINT job_audit_event_pkey PRIMARY KEY (job_id, event_id);


--
-- TOC entry 4930 (class 2606 OID 146533)
-- Name: job_evidence job_evidence_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.job_evidence
    ADD CONSTRAINT job_evidence_pkey PRIMARY KEY (evidence_id);


--
-- TOC entry 4912 (class 2606 OID 146300)
-- Name: media_asset media_asset_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.media_asset
    ADD CONSTRAINT media_asset_pkey PRIMARY KEY (id);


--
-- TOC entry 4914 (class 2606 OID 146310)
-- Name: organization organization_code_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_code_key UNIQUE (code);


--
-- TOC entry 4916 (class 2606 OID 146312)
-- Name: organization organization_email_domain_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_email_domain_key UNIQUE (email_domain);


--
-- TOC entry 4918 (class 2606 OID 146308)
-- Name: organization organization_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT organization_pkey PRIMARY KEY (id);


--
-- TOC entry 4932 (class 2606 OID 146554)
-- Name: risk_characteristic risk_characteristic_code_key; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic
    ADD CONSTRAINT risk_characteristic_code_key UNIQUE (code);


--
-- TOC entry 4936 (class 2606 OID 146559)
-- Name: risk_characteristic_device_family risk_characteristic_device_family_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_family
    ADD CONSTRAINT risk_characteristic_device_family_pkey PRIMARY KEY (device_family_id, risk_characteristic_id);


--
-- TOC entry 4938 (class 2606 OID 146575)
-- Name: risk_characteristic_device_type risk_characteristic_device_type_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_type
    ADD CONSTRAINT risk_characteristic_device_type_pkey PRIMARY KEY (device_type_id, risk_characteristic_id);


--
-- TOC entry 4934 (class 2606 OID 146552)
-- Name: risk_characteristic risk_characteristic_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic
    ADD CONSTRAINT risk_characteristic_pkey PRIMARY KEY (id);


--
-- TOC entry 4924 (class 2606 OID 146325)
-- Name: rule_media_reference rule_media_reference_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT rule_media_reference_pkey PRIMARY KEY (rule_id, media_asset_id);


--
-- TOC entry 4922 (class 2606 OID 146320)
-- Name: rule rule_pkey; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT rule_pkey PRIMARY KEY (id);


--
-- TOC entry 4875 (class 2606 OID 146509)
-- Name: app_user unique_issuer_email; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT unique_issuer_email UNIQUE (issuer, email);


--
-- TOC entry 4877 (class 2606 OID 146199)
-- Name: app_user unique_issuer_subject; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT unique_issuer_subject UNIQUE (issuer, subject);


--
-- TOC entry 4920 (class 2606 OID 146507)
-- Name: organization unique_organization_managed_id; Type: CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.organization
    ADD CONSTRAINT unique_organization_managed_id UNIQUE (managed_id);



--
-- TOC entry 4925 (class 1259 OID 146523)
-- Name: job_audit_event_job_order; Type: INDEX; Schema: public; Owner: ra
--

CREATE INDEX job_audit_event_job_order ON public.job_audit_event USING btree (job_id, recorded_at, event_id);


--
-- TOC entry 4928 (class 1259 OID 146544)
-- Name: job_evidence_job_idx; Type: INDEX; Schema: public; Owner: ra
--

CREATE INDEX job_evidence_job_idx ON public.job_evidence USING btree (organization_id, job_id);


--
-- TOC entry 4900 (class 1259 OID 146505)
-- Name: uq_configuration_set_global; Type: INDEX; Schema: public; Owner: ra
--

CREATE UNIQUE INDEX uq_configuration_set_global ON public.configuration_set USING btree (device_type_id, scope_type) WHERE (organization_id IS NULL);


--
-- TOC entry 4987 (class 2620 OID 146248)
-- Name: configuration_payload configuration_payload_immutable; Type: TRIGGER; Schema: public; Owner: ra
--

CREATE TRIGGER configuration_payload_immutable BEFORE DELETE OR UPDATE ON public.configuration_payload FOR EACH ROW EXECUTE FUNCTION public.reject_configuration_payload_mutation();


--
-- TOC entry 4988 (class 2620 OID 146525)
-- Name: job_audit_event job_audit_event_immutable; Type: TRIGGER; Schema: public; Owner: ra
--

CREATE TRIGGER job_audit_event_immutable BEFORE DELETE OR UPDATE ON public.job_audit_event FOR EACH ROW EXECUTE FUNCTION public.reject_job_audit_event_mutation();


--
-- TOC entry 4943 (class 2606 OID 146339)
-- Name: config_section_definition created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4954 (class 2606 OID 146394)
-- Name: configuration_payload created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4956 (class 2606 OID 146404)
-- Name: configuration_section created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4960 (class 2606 OID 146424)
-- Name: configuration_set created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4965 (class 2606 OID 146449)
-- Name: configuration_version created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4970 (class 2606 OID 146469)
-- Name: rule created_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4969 (class 2606 OID 146464)
-- Name: device_type device_type_family_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.device_type
    ADD CONSTRAINT device_type_family_fk FOREIGN KEY (device_family) REFERENCES public.device_family(id);


--
-- TOC entry 4942 (class 2606 OID 146334)
-- Name: approval_rule fk_approval_rule_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.approval_rule
    ADD CONSTRAINT fk_approval_rule_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4948 (class 2606 OID 146364)
-- Name: configuration_change_log fk_config_changelog_user; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT fk_config_changelog_user FOREIGN KEY (changed_by_user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4949 (class 2606 OID 146369)
-- Name: configuration_change_log fk_config_changelog_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_change_log
    ADD CONSTRAINT fk_config_changelog_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4950 (class 2606 OID 146379)
-- Name: configuration_media_reference fk_config_media_asset; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_asset FOREIGN KEY (media_asset_id) REFERENCES public.media_asset(id);


--
-- TOC entry 4951 (class 2606 OID 146384)
-- Name: configuration_media_reference fk_config_media_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4952 (class 2606 OID 146389)
-- Name: configuration_media_reference fk_config_media_section_def; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_section_def FOREIGN KEY (section_definition) REFERENCES public.config_section_definition(section_key);


--
-- TOC entry 4953 (class 2606 OID 146374)
-- Name: configuration_media_reference fk_config_media_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_media_reference
    ADD CONSTRAINT fk_config_media_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4957 (class 2606 OID 146419)
-- Name: configuration_section fk_config_section_definition; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT fk_config_section_definition FOREIGN KEY (section_definition) REFERENCES public.config_section_definition(section_key);


--
-- TOC entry 4958 (class 2606 OID 146414)
-- Name: configuration_section fk_config_section_version; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT fk_config_section_version FOREIGN KEY (configuration_version_id) REFERENCES public.configuration_version(id);


--
-- TOC entry 4961 (class 2606 OID 146594)
-- Name: configuration_set fk_config_set_device_family; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT fk_config_set_device_family FOREIGN KEY (device_family_id) REFERENCES public.device_family(id);


--
-- TOC entry 4962 (class 2606 OID 146434)
-- Name: configuration_set fk_config_set_device_type; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT fk_config_set_device_type FOREIGN KEY (device_type_id) REFERENCES public.device_type(id);




--
-- TOC entry 4944 (class 2606 OID 146349)
-- Name: config_section_definition fk_config_set_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT fk_config_set_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4963 (class 2606 OID 146439)
-- Name: configuration_set fk_config_set_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT fk_config_set_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4966 (class 2606 OID 146444)
-- Name: configuration_version fk_config_version_approver; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT fk_config_version_approver FOREIGN KEY (approved_by_user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4967 (class 2606 OID 146459)
-- Name: configuration_version fk_config_version_set; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT fk_config_version_set FOREIGN KEY (configuration_set_id) REFERENCES public.configuration_set(id);


--
-- TOC entry 4946 (class 2606 OID 146359)
-- Name: config_section_rule fk_cs_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT fk_cs_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4947 (class 2606 OID 146354)
-- Name: config_section_rule fk_cs_rule_section; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_rule
    ADD CONSTRAINT fk_cs_rule_section FOREIGN KEY (configuration_section_id) REFERENCES public.configuration_section(id);


--
-- TOC entry 4971 (class 2606 OID 146479)
-- Name: rule fk_rule_device_family; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT fk_rule_device_family FOREIGN KEY (device_family_id) REFERENCES public.device_family(id);


--
-- TOC entry 4975 (class 2606 OID 146489)
-- Name: rule_media_reference fk_rule_media_asset; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT fk_rule_media_asset FOREIGN KEY (media_asset_id) REFERENCES public.media_asset(id);


--
-- TOC entry 4976 (class 2606 OID 146494)
-- Name: rule_media_reference fk_rule_media_rule; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule_media_reference
    ADD CONSTRAINT fk_rule_media_rule FOREIGN KEY (rule_id) REFERENCES public.rule(id);


--
-- TOC entry 4972 (class 2606 OID 146484)
-- Name: rule fk_rule_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT fk_rule_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4973 (class 2606 OID 146587)
-- Name: rule fk_rule_risk_characteristic; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT fk_rule_risk_characteristic FOREIGN KEY (risk_characteristic_id) REFERENCES public.risk_characteristic(id);


--
-- TOC entry 4941 (class 2606 OID 146329)
-- Name: app_user fk_user_organization; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT fk_user_organization FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4977 (class 2606 OID 146499)
-- Name: user_role fk_user_role_user; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- TOC entry 4978 (class 2606 OID 146518)
-- Name: job_audit_event job_audit_event_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.job_audit_event
    ADD CONSTRAINT job_audit_event_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4979 (class 2606 OID 146539)
-- Name: job_evidence job_evidence_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.job_evidence
    ADD CONSTRAINT job_evidence_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- TOC entry 4980 (class 2606 OID 146534)
-- Name: job_evidence job_evidence_organization_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.job_evidence
    ADD CONSTRAINT job_evidence_organization_id_fkey FOREIGN KEY (organization_id) REFERENCES public.organization(id);


--
-- TOC entry 4945 (class 2606 OID 146344)
-- Name: config_section_definition modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.config_section_definition
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4955 (class 2606 OID 146399)
-- Name: configuration_payload modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_payload
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4959 (class 2606 OID 146409)
-- Name: configuration_section modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_section
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4964 (class 2606 OID 146429)
-- Name: configuration_set modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_set
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4968 (class 2606 OID 146454)
-- Name: configuration_version modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.configuration_version
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4974 (class 2606 OID 146474)
-- Name: rule modified_user_fk; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.rule
    ADD CONSTRAINT modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id);


--
-- TOC entry 4981 (class 2606 OID 146560)
-- Name: risk_characteristic_device_family risk_characteristic_device_family_device_family_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_family
    ADD CONSTRAINT risk_characteristic_device_family_device_family_id_fkey FOREIGN KEY (device_family_id) REFERENCES public.device_family(id);


--
-- TOC entry 4982 (class 2606 OID 146565)
-- Name: risk_characteristic_device_family risk_characteristic_device_family_risk_characteristic_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_family
    ADD CONSTRAINT risk_characteristic_device_family_risk_characteristic_id_fkey FOREIGN KEY (risk_characteristic_id) REFERENCES public.risk_characteristic(id);


--
-- TOC entry 4983 (class 2606 OID 146576)
-- Name: risk_characteristic_device_type risk_characteristic_device_type_device_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_type
    ADD CONSTRAINT risk_characteristic_device_type_device_type_id_fkey FOREIGN KEY (device_type_id) REFERENCES public.device_type(id);


--
-- TOC entry 4984 (class 2606 OID 146581)
-- Name: risk_characteristic_device_type risk_characteristic_device_type_risk_characteristic_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: ra
--

ALTER TABLE ONLY public.risk_characteristic_device_type
    ADD CONSTRAINT risk_characteristic_device_type_risk_characteristic_id_fkey FOREIGN KEY (risk_characteristic_id) REFERENCES public.risk_characteristic(id);


--
-- TOC entry 5140 (class 0 OID 0)
-- Dependencies: 7
-- Name: SCHEMA public; Type: ACL; Schema: -; Owner: ra
--

REVOKE USAGE ON SCHEMA public FROM PUBLIC;

CREATE TABLE public.device (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    organization_id bigint NOT NULL REFERENCES public.organization(id),
    identifier varchar(255) NOT NULL,
    device_type_id bigint NOT NULL REFERENCES public.device_type(id),
    CONSTRAINT device_identity_unique UNIQUE (organization_id, identifier),
    CONSTRAINT device_id_organization_unique UNIQUE (id, organization_id)
);

CREATE SEQUENCE public.job_id_seq
    START WITH 1
    INCREMENT BY 1
    MINVALUE 1
    MAXVALUE 9007199254740991;

ALTER SEQUENCE public.job_id_seq OWNER TO ra;

CREATE TABLE public.job (
    id bigint PRIMARY KEY CHECK (id BETWEEN 1 AND 9007199254740991),
    organization_id bigint NOT NULL REFERENCES public.organization(id),
    device_id bigint NOT NULL,
    operator_id bigint NOT NULL REFERENCES public.app_user(id),
    configuration_payload_id bigint NOT NULL REFERENCES public.configuration_payload(id),
    status varchar(255) NOT NULL CHECK (status IN ('IN_PROGRESS', 'ESCALATED', 'ON_HOLD', 'IN_REPAIR', 'REPAIRED', 'PENDING_EVIDENCE', 'COMPLETED', 'SCRAPPED', 'TERMINATED', 'FAILED')),
    cursor text,
    action_revision bigint NOT NULL,
    current_action text,
    escalation_context text,
    created_at timestamp with time zone NOT NULL,
    record_version bigint NOT NULL DEFAULT 0,
    workflow_write_count bigint NOT NULL DEFAULT 0,
    FOREIGN KEY (device_id, organization_id) REFERENCES public.device(id, organization_id)
);
CREATE INDEX job_organization_created_idx ON public.job (organization_id, created_at, id);

CREATE TABLE public.job_step (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL REFERENCES public.job(id),
    step_key varchar(255) NOT NULL,
    position integer NOT NULL,
    state text,
    CONSTRAINT job_step_position_unique UNIQUE (job_id, position)
);

CREATE TABLE public.job_attempt (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_step_id bigint NOT NULL REFERENCES public.job_step(id),
    action_revision bigint NOT NULL,
    answers text NOT NULL,
    notes text,
    evidence_references text NOT NULL,
    outcome text NOT NULL,
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    recorded_at timestamp with time zone NOT NULL
);
CREATE INDEX job_attempt_step_idx ON public.job_attempt (job_step_id, id);

CREATE TABLE public.job_escalation_history (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL REFERENCES public.job(id),
    event_type varchar(255) NOT NULL,
    detail text NOT NULL,
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    recorded_at timestamp with time zone NOT NULL
);
CREATE INDEX job_escalation_history_job_idx ON public.job_escalation_history (job_id, id);

CREATE TABLE public.job_idempotency_result (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL REFERENCES public.job(id),
    idempotency_key varchar(255) NOT NULL,
    request_fingerprint varchar(255) NOT NULL,
    response text NOT NULL,
    CONSTRAINT job_idempotency_key_unique UNIQUE (job_id, idempotency_key)
);

CREATE FUNCTION public.reject_job_history_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'job history rows are immutable';
END;
$$;
CREATE TRIGGER job_attempt_immutable BEFORE UPDATE OR DELETE ON public.job_attempt
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();
CREATE TRIGGER job_escalation_history_immutable BEFORE UPDATE OR DELETE ON public.job_escalation_history
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();
CREATE TRIGGER job_idempotency_result_immutable BEFORE UPDATE OR DELETE ON public.job_idempotency_result
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.job_workflow_state (
    job_id bigint PRIMARY KEY REFERENCES public.job(id),
    snapshot text NOT NULL,
    lifecycle varchar NOT NULL,
    cursor_occurrence_id varchar,
    cursor_rule_id varchar,
    CHECK ((cursor_occurrence_id IS NULL) = (cursor_rule_id IS NULL))
);

CREATE TABLE public.job_workflow_event (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL REFERENCES public.job(id),
    event_type varchar NOT NULL,
    decision varchar,
    priority varchar,
    cursor_occurrence_id varchar,
    cursor_rule_id varchar,
    actor_issuer varchar,
    actor_subject varchar,
    justification text,
    outstanding_disposition_evidence boolean NOT NULL DEFAULT false,
    resolved_disposition varchar,
    recorded_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((event_type = 'REVIEW' AND decision IS NOT NULL AND decision IN ('RESUME', 'REPAIR', 'SCRAP_DEVICE', 'TERMINATE')
        AND priority IS NOT NULL AND priority IN ('NORMAL', 'URGENT') AND cursor_occurrence_id IS NOT NULL AND cursor_rule_id IS NOT NULL
        AND actor_issuer IS NOT NULL AND actor_subject IS NOT NULL AND justification IS NOT NULL
        AND length(trim(justification)) > 0)
        OR (event_type = 'REPAIR_DECISION' AND decision IN ('REPAIR_DONE', 'HOLD', 'SCRAP_DEVICE')
        AND decision IS NOT NULL AND priority IS NULL AND cursor_occurrence_id IS NOT NULL AND cursor_rule_id IS NOT NULL
        AND actor_issuer IS NOT NULL AND actor_subject IS NOT NULL AND justification IS NOT NULL
        AND length(trim(justification)) > 0)
        OR (event_type = 'TERMINATE' AND decision IS NULL AND priority IS NULL
        AND cursor_occurrence_id IS NOT NULL AND cursor_rule_id IS NOT NULL
        AND actor_issuer IS NOT NULL AND actor_subject IS NOT NULL AND justification IS NOT NULL
        AND length(trim(justification)) > 0)
        OR (event_type NOT IN ('REVIEW', 'TERMINATE', 'REPAIR_DECISION') AND decision IS NULL AND priority IS NULL
        AND ((event_type IN ('HELP', 'TECH_REVIEW', 'HOLD', 'RESUME', 'GO_BACK', 'UNDO', 'EVIDENCE_RESOLVED') AND cursor_occurrence_id IS NOT NULL AND cursor_rule_id IS NOT NULL)
            OR (event_type NOT IN ('HELP', 'TECH_REVIEW', 'HOLD', 'RESUME', 'GO_BACK', 'UNDO', 'EVIDENCE_RESOLVED') AND cursor_occurrence_id IS NULL AND cursor_rule_id IS NULL))
        AND actor_issuer IS NULL
        AND actor_subject IS NULL AND justification IS NULL)),
    CHECK (NOT outstanding_disposition_evidence OR event_type IN ('ANSWER', 'REVIEW', 'REPAIR_DECISION')),
    CHECK ((event_type = 'EVIDENCE_RESOLVED' AND resolved_disposition IS NOT NULL AND resolved_disposition IN ('COMPLETED', 'SCRAPPED'))
        OR (event_type <> 'EVIDENCE_RESOLVED' AND resolved_disposition IS NULL)),
    UNIQUE (id, job_id)
);

CREATE TABLE public.job_workflow_rule_answer (
    event_id bigint NOT NULL,
    job_id bigint NOT NULL,
    occurrence_id varchar NOT NULL,
    rule_id varchar NOT NULL,
    answer varchar NOT NULL CHECK (answer IN ('PASS', 'FAIL')),
    PRIMARY KEY (event_id, occurrence_id, rule_id),
    FOREIGN KEY (event_id, job_id) REFERENCES public.job_workflow_event(id, job_id)
);

CREATE TABLE public.job_workflow_invalidation (
    event_id bigint NOT NULL,
    job_id bigint NOT NULL,
    occurrence_id varchar NOT NULL,
    rule_id varchar NOT NULL,
    PRIMARY KEY (event_id, occurrence_id, rule_id),
    FOREIGN KEY (event_id, job_id) REFERENCES public.job_workflow_event(id, job_id)
);

CREATE INDEX job_workflow_event_job_idx ON public.job_workflow_event(job_id, id);
CREATE TRIGGER job_workflow_event_immutable BEFORE UPDATE OR DELETE ON public.job_workflow_event
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();
CREATE TRIGGER job_workflow_rule_answer_immutable BEFORE UPDATE OR DELETE ON public.job_workflow_rule_answer
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();
CREATE TRIGGER job_workflow_invalidation_immutable BEFORE UPDATE OR DELETE ON public.job_workflow_invalidation
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.configuration_publication_gate (id integer PRIMARY KEY CHECK (id = 1));
INSERT INTO public.configuration_publication_gate (id) VALUES (1);
CREATE UNIQUE INDEX configuration_one_published_per_set
    ON public.configuration_version (configuration_set_id) WHERE status = 'PUBLISHED';

ALTER TABLE public.file_descriptor
    ADD CONSTRAINT file_descriptor_created_user_fk FOREIGN KEY (created_by) REFERENCES public.app_user(id),
    ADD CONSTRAINT file_descriptor_modified_user_fk FOREIGN KEY (modified_by) REFERENCES public.app_user(id),
    ADD CONSTRAINT file_descriptor_owner_fk FOREIGN KEY (owned_by) REFERENCES public.organization(id);

CREATE TABLE public.job_start_request (
    organization_id bigint NOT NULL REFERENCES public.organization(id),
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    token varchar(128) NOT NULL,
    device_type_id bigint NOT NULL,
    device_identifier text NOT NULL,
    job_id bigint NOT NULL REFERENCES public.job(id) DEFERRABLE INITIALLY DEFERRED,
    PRIMARY KEY (organization_id, actor_id, token)
);

CREATE TABLE public.staged_workflow_evidence_lock (id integer PRIMARY KEY CHECK (id BETWEEN 0 AND 255));
INSERT INTO public.staged_workflow_evidence_lock (id) SELECT generate_series(0, 255);

CREATE TABLE public.staged_workflow_evidence (
    evidence_id uuid PRIMARY KEY,
    organization_id bigint NOT NULL REFERENCES public.organization(id),
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    start_token varchar(128),
    job_id bigint REFERENCES public.job(id),
    context varchar(16) NOT NULL CHECK (context IN ('INTAKE', 'DEFECT', 'FINAL')),
    content_type varchar(128) NOT NULL,
    sha256 varchar(64) NOT NULL,
    file_id bigint REFERENCES public.file_descriptor(id),
    expected_revision bigint,
    result_revision bigint,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((start_token IS NOT NULL AND job_id IS NULL AND context = 'INTAKE' AND expected_revision IS NULL AND result_revision IS NULL)
        OR (start_token IS NULL AND job_id IS NOT NULL AND expected_revision IS NOT NULL))
);

CREATE TABLE public.workflow_evidence_association (
    evidence_id uuid PRIMARY KEY REFERENCES public.staged_workflow_evidence(evidence_id),
    job_id bigint NOT NULL REFERENCES public.job(id),
    event_id bigint NOT NULL,
    context varchar(16) NOT NULL CHECK (context IN ('INTAKE', 'DEFECT', 'FINAL')),
    occurrence_id varchar,
    rule_id varchar,
    disposition varchar,
    FOREIGN KEY (event_id, job_id) REFERENCES public.job_workflow_event(id, job_id),
    FOREIGN KEY (event_id, occurrence_id, rule_id)
        REFERENCES public.job_workflow_rule_answer(event_id, occurrence_id, rule_id),
    CHECK ((context = 'DEFECT' AND occurrence_id IS NOT NULL AND rule_id IS NOT NULL AND disposition IS NULL)
        OR (context = 'INTAKE' AND occurrence_id IS NULL AND rule_id IS NULL AND disposition IS NULL)
        OR (context = 'FINAL' AND occurrence_id IS NULL AND rule_id IS NULL AND disposition IS NOT NULL AND disposition IN ('COMPLETED', 'SCRAPPED', 'TERMINATED')))
);
CREATE INDEX workflow_evidence_association_job_idx ON public.workflow_evidence_association(job_id, event_id);
CREATE TRIGGER workflow_evidence_association_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_association
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.workflow_evidence_correction (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    original_evidence_id uuid NOT NULL REFERENCES public.workflow_evidence_association(evidence_id),
    previous_id bigint,
    replacement_evidence_id uuid NOT NULL UNIQUE REFERENCES public.workflow_evidence_association(evidence_id),
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    reason text NOT NULL CHECK (length(trim(reason)) > 0),
    recorded_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, original_evidence_id),
    UNIQUE (previous_id),
    FOREIGN KEY (previous_id, original_evidence_id) REFERENCES public.workflow_evidence_correction(id, original_evidence_id),
    CHECK (replacement_evidence_id <> original_evidence_id),
    CHECK (previous_id IS NULL OR previous_id < id)
);
CREATE UNIQUE INDEX workflow_evidence_correction_first_unique ON public.workflow_evidence_correction(original_evidence_id) WHERE previous_id IS NULL;
CREATE INDEX workflow_evidence_correction_original_idx ON public.workflow_evidence_correction(original_evidence_id, id);
CREATE FUNCTION public.validate_workflow_evidence_correction() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.workflow_evidence_association original
        JOIN public.workflow_evidence_association replacement ON replacement.evidence_id = NEW.replacement_evidence_id
        WHERE original.evidence_id = NEW.original_evidence_id
          AND original.job_id = replacement.job_id AND original.event_id = replacement.event_id
          AND original.context = replacement.context
          AND original.occurrence_id IS NOT DISTINCT FROM replacement.occurrence_id
          AND original.rule_id IS NOT DISTINCT FROM replacement.rule_id
          AND original.disposition IS NOT DISTINCT FROM replacement.disposition
    ) THEN
        RAISE EXCEPTION 'correction evidence associations must have the same scope';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER workflow_evidence_correction_scope BEFORE INSERT ON public.workflow_evidence_correction
    FOR EACH ROW EXECUTE FUNCTION public.validate_workflow_evidence_correction();
CREATE TRIGGER workflow_evidence_correction_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_correction
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.workflow_evidence_correction_request (
    job_id bigint NOT NULL REFERENCES public.job(id),
    token varchar(128) NOT NULL,
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    expected_revision bigint NOT NULL,
    original_evidence_id uuid NOT NULL REFERENCES public.workflow_evidence_association(evidence_id),
    current_evidence_id uuid NOT NULL REFERENCES public.workflow_evidence_association(evidence_id),
    replacement_evidence_id uuid NOT NULL REFERENCES public.workflow_evidence_association(evidence_id),
    reason text NOT NULL CHECK (length(trim(reason)) > 0),
    PRIMARY KEY (job_id, token)
);
CREATE TRIGGER workflow_evidence_correction_request_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_correction_request
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.workflow_evidence_requirement (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL REFERENCES public.job(id),
    event_id bigint NOT NULL,
    context varchar(16) NOT NULL CHECK (context IN ('INTAKE', 'DEFECT', 'FINAL')),
    occurrence_id varchar,
    rule_id varchar,
    disposition varchar,
    FOREIGN KEY (event_id, job_id) REFERENCES public.job_workflow_event(id, job_id),
    FOREIGN KEY (event_id, occurrence_id, rule_id) REFERENCES public.job_workflow_rule_answer(event_id, occurrence_id, rule_id),
    CHECK ((context = 'DEFECT' AND occurrence_id IS NOT NULL AND rule_id IS NOT NULL AND disposition IS NULL)
        OR (context = 'INTAKE' AND occurrence_id IS NULL AND rule_id IS NULL AND disposition IS NULL)
        OR (context = 'FINAL' AND occurrence_id IS NULL AND rule_id IS NULL AND disposition IS NOT NULL AND disposition IN ('COMPLETED', 'SCRAPPED')))
);
CREATE UNIQUE INDEX workflow_evidence_requirement_scope_unique ON public.workflow_evidence_requirement
    (event_id, context, COALESCE(occurrence_id, ''), COALESCE(rule_id, ''));
CREATE INDEX workflow_evidence_requirement_job_idx ON public.workflow_evidence_requirement(job_id, event_id);
CREATE TRIGGER workflow_evidence_requirement_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_requirement
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.workflow_evidence_waiver (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    requirement_id bigint NOT NULL REFERENCES public.workflow_evidence_requirement(id),
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    reason text NOT NULL CHECK (length(trim(reason)) > 0),
    recorded_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX workflow_evidence_waiver_requirement_idx ON public.workflow_evidence_waiver(requirement_id, id);
CREATE TRIGGER workflow_evidence_waiver_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_waiver
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();

CREATE TABLE public.workflow_evidence_resolution_request (
    job_id bigint NOT NULL REFERENCES public.job(id),
    token varchar(128) NOT NULL,
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    requirement_id bigint NOT NULL REFERENCES public.workflow_evidence_requirement(id),
    expected_revision bigint NOT NULL,
    evidence_id uuid,
    reason text,
    PRIMARY KEY (job_id, token),
    CHECK ((evidence_id IS NOT NULL AND reason IS NULL) OR
           (evidence_id IS NULL AND reason IS NOT NULL AND length(trim(reason)) > 0))
);
CREATE TRIGGER workflow_evidence_resolution_request_immutable BEFORE UPDATE OR DELETE ON public.workflow_evidence_resolution_request
    FOR EACH ROW EXECUTE FUNCTION public.reject_job_history_mutation();


-- Completed on 2026-11-28 19:54:45

--
-- PostgreSQL database dump complete
--

