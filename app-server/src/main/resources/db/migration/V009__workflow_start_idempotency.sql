CREATE TABLE public.workflow_start_idempotency (
    organization_id bigint NOT NULL REFERENCES public.organization(id),
    actor_id bigint NOT NULL REFERENCES public.app_user(id),
    token varchar(128) NOT NULL,
    device_type_id bigint NOT NULL,
    device_identifier text NOT NULL,
    job_id uuid NOT NULL REFERENCES public.job(id) DEFERRABLE INITIALLY DEFERRED,
    PRIMARY KEY (organization_id, actor_id, token)
);