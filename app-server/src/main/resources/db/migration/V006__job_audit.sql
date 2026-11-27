CREATE TABLE job_audit_event (
    job_id varchar(255) NOT NULL,
    event_id varchar(255) NOT NULL,
    organization_id bigint NOT NULL REFERENCES organization(id),
    event_type varchar(100) NOT NULL,
    detail text NOT NULL,
    actor_issuer varchar(512) NOT NULL,
    actor_subject varchar(255) NOT NULL,
    recorded_at timestamp with time zone NOT NULL DEFAULT current_timestamp,
    PRIMARY KEY (job_id, event_id)
);

CREATE INDEX job_audit_event_job_order ON job_audit_event (job_id, recorded_at, event_id);

CREATE FUNCTION reject_job_audit_event_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'job audit events are immutable';
END;
$$;
CREATE TRIGGER job_audit_event_immutable BEFORE UPDATE OR DELETE ON job_audit_event
    FOR EACH ROW EXECUTE FUNCTION reject_job_audit_event_mutation();
