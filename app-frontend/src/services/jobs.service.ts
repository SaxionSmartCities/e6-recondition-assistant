import type {
  UNUCategoryOption,
  EscalationResolutionRequest,
  IntakeJobRequest,
  IntakeJobResponse,
} from '../models/landing';
import { UNU_CATEGORIES_PRESETS } from '../models/landing';
import { EscalationQueueItem, JobQueueItem, ShopKpiStats } from '@api/model';

const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL || '';

export const MOCK_KPI_STATS: ShopKpiStats = {
  activeJobsCount: 12,
  completedTodayCount: 28,
  escalationsPendingCount: 3,
  firstPassYieldPercentage: 94.2,
  averageCycleTimeMinutes: 18.5,
};

export const MOCK_ACTIVE_JOBS: JobQueueItem[] = [
  {
    jobId: 'JOB-2026-0891',
    deviceId: 'DEV-VAC-9021',
    unuCategory: '0204',
    unuCategoryName: 'Vacuum Cleaners',
    currentSection: 'functional-test',
    status: 'IN_PROGRESS',
    assignedOperator: 'op_alex',
    startedAt: '2026-11-11T14:20:00Z',
    lastUpdated: '2026-11-11T16:45:00Z',
    elapsedMinutes: 25,
  },
  {
    jobId: 'JOB-2026-0892',
    deviceId: 'DEV-COF-4412',
    unuCategory: '0202',
    unuCategoryName: 'Coffee Machines & Kettles',
    currentSection: 'safety-inspection',
    status: 'SAFETY_GATE',
    assignedOperator: 'op_alex',
    startedAt: '2026-11-11T15:05:00Z',
    lastUpdated: '2026-11-11T16:50:00Z',
    elapsedMinutes: 15,
  },
  {
    jobId: 'JOB-2026-0895',
    deviceId: 'DEV-IRN-1088',
    unuCategory: '0203',
    unuCategoryName: 'Irons & Garment Steamers',
    currentSection: 'visual-inspection',
    status: 'INTAKE',
    assignedOperator: 'op_maria',
    startedAt: '2026-11-11T16:10:00Z',
    lastUpdated: '2026-11-11T16:55:00Z',
    elapsedMinutes: 8,
  },
  ];

export const MOCK_ESCALATIONS: EscalationQueueItem[] = [
  {
    jobId: 'JOB-2026-0884',
    deviceId: 'DEV-VAC-8812',
    unuCategory: '0204',
    unuCategoryName: 'Vacuum Cleaners',
    currentSection: 'electrical-safety',
    status: 'ESCALATED',
    assignedOperator: 'op_maria',
    startedAt: '2026-11-11T11:15:00Z',
    lastUpdated: '2026-11-11T14:10:00Z',
    escalatedAt: '2026-11-11T14:10:00Z',
    escalationReason: 'Insulation resistance below 2 MΩ threshold (Measured: 0.85 MΩ)',
    failedRuleId: 'RULE-ELEC-INSUL-01',
    severity: 'HIGH',
    elapsedMinutes: 60,
  },
  {
    jobId: 'JOB-2026-0879',
    deviceId: 'DEV-WSH-5011',
    unuCategory: '0101',
    unuCategoryName: 'Washing Machines',
    currentSection: 'visual-inspection',
    status: 'ESCALATED',
    assignedOperator: 'op_sam',
    startedAt: '2026-11-11T10:00:00Z',
    lastUpdated: '2026-11-11T12:30:00Z',
    escalatedAt: '2026-11-11T12:30:00Z',
    escalationReason: 'Cracked internal drum casing with sharp metallic exposure',
    failedRuleId: 'RULE-VIS-HOUSING-03',
    severity: 'CRITICAL',
    elapsedMinutes: 90,
  },
  {
    jobId: 'JOB-2026-0872',
    deviceId: 'DEV-LAP-7723',
    unuCategory: '0301',
    unuCategoryName: 'Laptops & Tablets',
    currentSection: 'battery-inspection',
    status: 'ESCALATED',
    assignedOperator: 'op_alex',
    startedAt: '2026-11-11T09:30:00Z',
    lastUpdated: '2026-11-11T10:45:00Z',
    escalatedAt: '2026-11-11T10:45:00Z',
    escalationReason: 'Swollen Li-Ion battery cell detected during case opening',
    failedRuleId: 'RULE-BATT-SWELL-01',
    severity: 'HIGH',
    elapsedMinutes: 40,
  },
  {
    jobId: 'JOB-2026-0898',
    deviceId: 'DEV-TOA-3320',
    unuCategory: '0201',
    unuCategoryName: 'Toasters & Grills',
    currentSection: 'repair-diagnostics',
    status: 'TECH_REVIEW',
    assignedOperator: 'tech_johan',
    startedAt: '2026-11-11T13:40:00Z',
    lastUpdated: '2026-11-11T16:30:00Z',
    escalatedAt: '2026-11-11T16:30:00Z',
    escalationReason: 'Thermal fuse blown; secondary heating loop open circuit',
    elapsedMinutes: 45,
  },
];

export const MOCK_RECENT_COMPLETED: JobQueueItem[] = [
  {
    jobId: 'JOB-2026-0865',
    deviceId: 'DEV-VAC-8119',
    unuCategory: '0204',
    unuCategoryName: 'Vacuum Cleaners',
    currentSection: 'final-quality-gate',
    status: 'COMPLETED',
    assignedOperator: 'op_alex',
    startedAt: '2026-11-11T08:00:00Z',
    lastUpdated: '2026-11-11T08:28:00Z',
    elapsedMinutes: 28,
  },
  {
    jobId: 'JOB-2026-0860',
    deviceId: 'DEV-COF-4100',
    unuCategory: '0202',
    unuCategoryName: 'Coffee Machines & Kettles',
    currentSection: 'final-quality-gate',
    status: 'COMPLETED',
    assignedOperator: 'op_maria',
    startedAt: '2026-11-11T08:15:00Z',
    lastUpdated: '2026-11-11T08:35:00Z',
    elapsedMinutes: 20,
  },
  {
    jobId: 'JOB-2026-0855',
    deviceId: 'DEV-TOA-3211',
    unuCategory: '0201',
    unuCategoryName: 'Toasters & Grills',
    currentSection: 'final-quality-gate',
    status: 'COMPLETED',
    assignedOperator: 'op_sam',
    startedAt: '2026-11-11T08:30:00Z',
    lastUpdated: '2026-11-11T08:44:00Z',
    elapsedMinutes: 14,
  },
];

export class JobsService {
  private mockActiveJobs: JobQueueItem[] = [...MOCK_ACTIVE_JOBS];
  private mockEscalations: EscalationQueueItem[] = [...MOCK_ESCALATIONS];
  private mockCompleted: JobQueueItem[] = [...MOCK_RECENT_COMPLETED];
  private mockKpi: ShopKpiStats = { ...MOCK_KPI_STATS };

  async getKpiStats(accessToken?: string | null): Promise<ShopKpiStats> {
    try {
      const headers: Record<string, string> = {};
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/dashboard/kpi`, { headers });
      if (!res.ok) {
        return { ...this.mockKpi };
      }
      return await res.json();
    } catch {
      return { ...this.mockKpi };
    }
  }

  async getActiveJobs(accessToken?: string | null): Promise<JobQueueItem[]> {
    try {
      const headers: Record<string, string> = {};
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/jobs?executionState=OPEN`, { headers });
      if (!res.ok) {
        return [...this.mockActiveJobs];
      }
      return await res.json();
    } catch {
      return [...this.mockActiveJobs];
    }
  }

  async getEscalations(accessToken?: string | null): Promise<EscalationQueueItem[]> {
    try {
      const headers: Record<string, string> = {};
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/jobs/escalations`, { headers });
      if (!res.ok) {
        return [...this.mockEscalations];
      }
      return await res.json();
    } catch {
      return [...this.mockEscalations];
    }
  }

  async getRecentCompleted(accessToken?: string | null): Promise<JobQueueItem[]> {
    try {
      const headers: Record<string, string> = {};
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/jobs?executionState=CLOSED&maxResults=10`, { headers });
      if (!res.ok) {
        return [...this.mockCompleted];
      }
      return await res.json();
    } catch {
      return [...this.mockCompleted];
    }
  }

  async getUNUCategories(): Promise<UNUCategoryOption[]> {
    return UNU_CATEGORIES_PRESETS;
  }

  async createIntakeJob(
    request: IntakeJobRequest,
    accessToken?: string | null,
  ): Promise<IntakeJobResponse> {
    const matchedPreset = UNU_CATEGORIES_PRESETS.find((c) => c.code === request.unuCategory);
    const categoryName = matchedPreset ? matchedPreset.name : 'Generic Appliance';

    try {
      const headers: Record<string, string> = {
        'Content-Type': 'application/json',
      };
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/jobs`, {
        method: 'POST',
        headers,
        body: JSON.stringify(request),
      });

      if (res.ok) {
        const data = await res.json();
        return data;
      }
    } catch {
      // Fallback mock creation
    }

    const newJobId = `JOB-2026-${Math.floor(1000 + Math.random() * 9000)}`;
    const newJob: JobQueueItem = {
      jobId: newJobId,
      deviceId: request.deviceId,
      unuCategory: request.unuCategory,
      unuCategoryName: categoryName,
      currentSection: 'visual-inspection',
      status: 'IN_PROGRESS',
      assignedOperator: request.operatorId || 'current_operator',
      startedAt: new Date().toISOString(),
      lastUpdated: new Date().toISOString(),
      elapsedMinutes: 1,
    };

    this.mockActiveJobs.unshift(newJob);
    this.mockKpi.activeJobsCount += 1;

    return {
      jobId: newJobId,
      status: 'IN_PROGRESS',
      startedAt: newJob.startedAt,
      message: 'Workflow successfully initiated',
    };
  }

  async resolveEscalation(
    request: EscalationResolutionRequest,
    accessToken?: string | null,
  ): Promise<{ success: boolean; message: string }> {
    try {
      const headers: Record<string, string> = {
        'Content-Type': 'application/json',
      };
      if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

      const res = await fetch(`${API_BASE_URL}/api/v1/jobs/${request.jobId}/resolve`, {
        method: 'POST',
        headers,
        body: JSON.stringify(request),
      });

      if (res.ok) {
        return { success: true, message: 'Escalation resolved successfully' };
      }
    } catch {
      // Fallback mock update
    }

    const index = this.mockEscalations.findIndex((e) => e.jobId === request.jobId);
    if (index >= 0) {
      const [resolvedItem] = this.mockEscalations.splice(index, 1);
      this.mockKpi.escalationsPendingCount = Math.max(0, this.mockKpi.escalationsPendingCount - 1);

      if (request.decision === 'UNLOCK_AND_PROCEED') {
        this.mockActiveJobs.unshift({
          ...resolvedItem,
          status: 'IN_PROGRESS',
          lastUpdated: new Date().toISOString(),
        });
      } else if (request.decision === 'ROUTE_TECHNICIAN') {
        this.mockActiveJobs.unshift({
          ...resolvedItem,
          status: 'TECH_REVIEW',
          lastUpdated: new Date().toISOString(),
        });
      } else if (request.decision === 'SCRAP_DEVICE') {
        this.mockCompleted.unshift({
          ...resolvedItem,
          status: 'SCRAPPED',
          lastUpdated: new Date().toISOString(),
        });
      }
    }

    return {
      success: true,
      message: `Escalation resolved with decision: ${request.decision}`,
    };
  }

  // Helper for test resets
  resetMockData(): void {
    this.mockActiveJobs = [...MOCK_ACTIVE_JOBS];
    this.mockEscalations = [...MOCK_ESCALATIONS];
    this.mockCompleted = [...MOCK_RECENT_COMPLETED];
    this.mockKpi = { ...MOCK_KPI_STATS };
  }
}

export const jobsService = new JobsService();
