import type { WorkflowAnswerRequest, WorkflowCommandRequest, WorkflowReviewRequest, WorkflowStartRequest } from '@api/model';
import { appServerApi } from './api';

export const workflowService = {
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
  async command(jobId: string, request: WorkflowCommandRequest) {
    return (await appServerApi.workflowJobs.commandWorkflowJob(jobId, request)).data;
  },
  async review(jobId: string, request: WorkflowReviewRequest) {
    return (await appServerApi.workflowJobs.reviewWorkflowJob(jobId, request)).data;
  },
};
