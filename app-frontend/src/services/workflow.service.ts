import type { WorkflowAnswerPreviewRequest, WorkflowAnswerRequest, WorkflowCommandRequest, WorkflowEvidenceCorrectionRequest, WorkflowEvidenceResolution, WorkflowRepairRequest, WorkflowReviewRequest, WorkflowStartRequest } from '@api/model';
import { appServerApi } from './api';

export type WorkflowCommand = WorkflowCommandRequest;

export type WorkflowPayload = { formatVersion: number; sections: { occurrenceId: string; displayName: string; rules: { ruleId: string; type: string; displayName: string; instructions?: string | null; hazardousAnswer?: string | null }[] }[] };

export const workflowService = {
  async payload(id: number): Promise<WorkflowPayload> {
    if (!Number.isSafeInteger(id) || id < 1) throw new Error('Invalid configuration payload ID');
    const data: unknown = (await appServerApi.configurationPayloads.getConfigurationPayload(id)).data;
    if (!data || typeof data !== 'object' || Array.isArray(data)) throw new Error('Invalid workflow payload');
    const payload = data as WorkflowPayload;
    if (![1, 2, 3].includes(payload.formatVersion) || !Array.isArray(payload.sections) || payload.sections.some((section) =>
      !section || typeof section.occurrenceId !== 'string' || typeof section.displayName !== 'string' || !Array.isArray(section.rules) || section.rules.some((rule) =>
        !rule || typeof rule.ruleId !== 'string' || typeof rule.type !== 'string' || typeof rule.displayName !== 'string'))) throw new Error('Invalid workflow payload');
    return payload;
  },
  async evidenceHistory(jobId: string) {
    const data = (await appServerApi.workflowEvidenceAssociations.getWorkflowEvidenceHistory(jobId)).data;
    if (!data || !Number.isSafeInteger(data.revision) || data.revision < 0 || typeof data.canCorrect !== 'boolean' || !Array.isArray(data.items)) throw new Error('Invalid workflow evidence history');
    return data;
  },
  async correctEvidence(jobId: string, request: WorkflowEvidenceCorrectionRequest) {
    return (await appServerApi.workflowEvidenceAssociations.correctWorkflowEvidence(jobId, request)).data;
  },
  async evidence(jobId: string) {
    const response = await appServerApi.workflowEvidenceAssociations.listWorkflowEvidenceAssociations(jobId);
    if (!Array.isArray(response.data)) throw new Error('Invalid workflow evidence response');
    return response.data;
  },
  async stageIntake(evidenceId: string, startToken: string, file: File) {
    return (await appServerApi.stagedWorkflowEvidence.stagePreStartEvidence(
      evidenceId, startToken, 'INTAKE', file, { headers: { 'Content-Type': file.type } },
    )).data;
  },
  async stageJobEvidence(jobId: string, evidenceId: string, revision: number, context: 'INTAKE' | 'DEFECT' | 'FINAL', file: File) {
    return (await appServerApi.stagedWorkflowEvidence.stageJobEvidence(
      jobId, evidenceId, revision, context, file, { headers: { 'Content-Type': file.type } },
    )).data;
  },
  async availability(deviceTypeId: number) {
    const response = await appServerApi.workflowJobs.getWorkflowAvailability(deviceTypeId);
    if (typeof response.data?.available !== 'boolean') throw new Error('Invalid availability response');
    return response.data;
  },
  async list(offset: number, limit: number) {
    const response = await appServerApi.workflowJobs.listWorkflowJobs(offset, limit);
    if (!Array.isArray(response.data)) throw new Error('Invalid workflow list response');
    return response.data;
  },
  async start(request: WorkflowStartRequest) {
    return (await appServerApi.workflowJobs.startWorkflowJob(request)).data;
  },
  async get(jobId: string) {
    return (await appServerApi.workflowJobs.getWorkflowJob(jobId)).data;
  },
  async requirements(jobId: string) {
    const data = (await appServerApi.workflowJobs.getWorkflowEvidenceRequirements(jobId)).data;
    if (!data || !Number.isSafeInteger(data.revision) || !Array.isArray(data.requirements) || typeof data.canAttach !== 'boolean' || typeof data.canWaive !== 'boolean') throw new Error('Invalid evidence requirements response');
    return data;
  },
  async resolveEvidence(jobId: string, requirementId: number, request: WorkflowEvidenceResolution) {
    return (await appServerApi.workflowJobs.resolveWorkflowEvidence(jobId, requirementId, request)).data;
  },
  async getTechnicians(jobId: string): Promise<{ displayName: string }[]> {
    const response = await appServerApi.workflowJobs.getWorkflowTechnicians(jobId);
    if (!Array.isArray(response.data) || response.data.some((technician) =>
      !technician || typeof technician.displayName !== 'string')) {
      throw new Error('Invalid workflow technicians response');
    }
    return response.data;
  },
  async answer(jobId: string, request: WorkflowAnswerRequest) {
    return (await appServerApi.workflowJobs.answerWorkflowJob(jobId, request)).data;
  },
  async previewAnswer(jobId: string, request: WorkflowAnswerPreviewRequest) {
    const data = (await appServerApi.workflowJobs.previewWorkflowAnswer(jobId, request)).data;
    if (!data || data.revision !== request.revision || ![null, undefined, 'COMPLETED', 'SCRAPPED'].includes(data.disposition)) throw new Error('Invalid answer preview');
    return data;
  },
  async command(jobId: string, request: WorkflowCommand) {
    return (await appServerApi.workflowJobs.commandWorkflowJob(jobId, request)).data;
  },
  async review(jobId: string, request: WorkflowReviewRequest) {
    return (await appServerApi.workflowJobs.reviewWorkflowJob(jobId, request)).data;
  },
  async repair(jobId: string, request: WorkflowRepairRequest) {
    return (await appServerApi.workflowJobs.decideWorkflowRepair(jobId, request)).data;
  },
};
