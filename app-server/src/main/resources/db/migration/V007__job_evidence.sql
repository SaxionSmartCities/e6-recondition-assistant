create table job_evidence (
  evidence_id varchar(36) primary key,
  job_id varchar(255) not null,
  organization_id bigint not null references organization(id),
  created_by bigint not null references app_user(id),
  content_type varchar(32) not null,
  content_sha256 varchar(64) not null,
  content_bytes bytea not null,
  created_at timestamptz not null default now()
);
create index job_evidence_job_idx on job_evidence (organization_id, job_id);
