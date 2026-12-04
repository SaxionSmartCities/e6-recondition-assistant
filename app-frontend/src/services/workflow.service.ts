import type { WorkflowAnswerRequest, WorkflowCommandRequest, WorkflowStartRequest } from '@api/model';
import { appServerApi } from './api';

export const workflowService = {
  async availability(deviceTypeId: number) {
    const response = await appServerApi.workflowJobs.getWorkflowAvailability(deviceTypeId);
    if (typeof response.data?.available !== 'boolean') throw new Error('Invalid availability response');
    return response.data;
  },
  async list(offset: number, limit: number) {
    return (await appServerApi.workflowJobs.listWorkflowJobs(offset, limit)).data;
  },
  async start(request: WorkflowStartRequest) {
    return (await appServerApi.workflowJobs.startWorkflowJob(request)).data;
  },
  async get(jobId: string) {
    return (await appServerApi.workflowJobs.getWorkflowJob(jobId)).data;
  },
  async answer(jobId: string, request: WorkflowAnswerRequest) {
    return (await appServerApi.workflowJobs.answerWorkflowJob(jobId, request)).data;
  },
  async command(jobId: string, request: WorkflowCommandRequest) {
    return (await appServerApi.workflowJobs.commandWorkflowJob(jobId, request)).data;
  },
};
