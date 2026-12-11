// Presentation-only shapes for the retired dashboard; these are not API contracts.
export type JobStatus = string;
export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export interface JobQueueItem {
  jobId: number;
  deviceId?: string;
  deviceTypeId?: number;
  deviceTypeName?: string;
  unuCategory?: string;
  unuCategoryName?: string;
  currentSection?: string | null;
  currentSectionKey?: string | null;
  status: JobStatus;
  assignedOperator?: string;
  startedAt: string;
  lastUpdated: string;
  thumbnailUrl?: string;
  elapsedMinutes?: number;
}
export interface EscalationQueueItem extends JobQueueItem {
  escalationReason: string;
  escalatedAt?: string;
  failedRuleId?: string;
  severity?: RiskLevel;
  evidencePhotoUrl?: string;
}
export interface ShopKpiStats {
  activeJobsCount: number;
  completedTodayCount: number;
  escalationsPendingCount: number;
  firstPassYieldPercentage: number;
  averageCycleTimeMinutes: number;
}

export type RolePerspective = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR';

export interface EscalationResolutionRequest {
  jobId: number;
  supervisorId?: number;
  decision: 'UNLOCK_AND_PROCEED' | 'RETRY_STEP' | 'SCRAP_DEVICE';
  justificationText: string;
  operatorInstructions?: string | null;
}

export interface IntakeJobRequest {
  deviceTypeId: number;
  deviceIdentifier: string;
}
