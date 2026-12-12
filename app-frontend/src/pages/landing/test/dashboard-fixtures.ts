import type { WorkflowDashboardJob, WorkflowDashboardStats } from '@api/model';

export const DASHBOARD_STATS: WorkflowDashboardStats = { active: 12, escalated: 3, completed: 28 };

export function dashboardJob(overrides: Partial<WorkflowDashboardJob> = {}): WorkflowDashboardJob {
  return {
    jobId: 891,
    organizationId: 1,
    status: 'IN_PROGRESS',
    createdAt: '2026-11-11T14:20:00Z',
    lastActivityAt: '2026-11-11T14:45:00Z',
    deviceIdentifier: 'DEV-VAC-9021',
    deviceTypeId: 17,
    deviceFamilyId: 204,
    operatorDisplayName: 'Alex Operator',
    currentSectionKey: 'functional-test',
    currentSectionName: 'Functional test',
    revision: 4,
    ...overrides,
  };
}

export function escalatedJob(overrides: Partial<WorkflowDashboardJob> = {}): WorkflowDashboardJob {
  return dashboardJob({
    jobId: 884,
    status: 'ESCALATED',
    deviceIdentifier: 'DEV-VAC-8812',
    currentSectionKey: 'electrical-safety',
    currentSectionName: 'Electrical safety',
    escalation: {
      escalatedAt: '2026-11-11T14:10:00Z',
      cause: 'RULE_FAILURE',
      ruleId: 'insulation',
      ruleDisplayName: 'Insulation resistance above 2 MΩ',
    },
    ...overrides,
  });
}
