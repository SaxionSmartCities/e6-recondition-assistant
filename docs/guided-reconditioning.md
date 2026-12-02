# Guided reconditioning: current implementation

> **Status: Current implementation; needs review.** This describes the existing runtime, not requirements for the new workflow. Update it as the runtime changes; the [workflow model](design/workflow-model.md) is authoritative for workflow behavior.

Start a job with its device type and identifier. Administrators select the target organization; other users operate within their own organization. The job uses a committed configuration snapshot. If startup reports an uncertain outcome, check the returned job ID before retrying; a retry can create another job.

Follow the current action and report the actual inspection outcome. A failed inspection may lead to corrective action and retest or escalation. Technicians and supervisors may review and resolve their organization's escalations; administrators have system-wide access. Resolutions require justification and remain subject to safety restrictions. After an uncertain step submission, reload and check the current action before retrying.

The current runtime accepts required, ordered sections containing safety-gate or inspection-point rules; unsupported or inconsistent configuration is rejected. Optional sections and rule-required photos are not currently supported. Consult `WorkflowConfigValidator` for the detailed validation contract.

Evidence uploads currently store JPEG or PNG bytes in PostgreSQL (maximum 5 MiB per image) and job-scoped metadata. This is temporary: a file service, retention policy, storage capacity planning and durable step associations remain outstanding. Job start, step submission and escalation resolution append audit entries identifying the authenticated human. Supervisor notification and end-to-end evidence enforcement are not yet implemented. Some dashboard reads still fall back to mock data when unavailable; escalation queue and resolution do not.

These journeys have not yet been verified end to end against deployed PostgreSQL, identity and frontend services. Existing Temporal executions and data are not migrated; database-backed snapshot and evidence verification remains outstanding.
