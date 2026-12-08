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

export type UserRoleType = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR' | 'ADMIN';

export type RolePerspective = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR';

export interface UNUCategoryOption {
  code: string;
  name: string;
  group: string;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
}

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

export const UNU_CATEGORIES_PRESETS: UNUCategoryOption[] = [
  { code: '0204', name: 'Vacuum Cleaners', group: 'Small Household Appliances', riskLevel: 'MEDIUM' },
  { code: '0201', name: 'Toasters & Grills', group: 'Small Household Appliances', riskLevel: 'LOW' },
  { code: '0202', name: 'Coffee Machines & Kettles', group: 'Small Household Appliances', riskLevel: 'MEDIUM' },
  { code: '0203', name: 'Irons & Garment Steamers', group: 'Small Household Appliances', riskLevel: 'HIGH' },
  { code: '0101', name: 'Washing Machines', group: 'Large Household Appliances', riskLevel: 'HIGH' },
  { code: '0102', name: 'Dishwashers', group: 'Large Household Appliances', riskLevel: 'HIGH' },
  { code: '0301', name: 'Laptops & Tablets', group: 'IT & Telecommunications', riskLevel: 'MEDIUM' },
  { code: '0401', name: 'Audio & Hi-Fi Equipment', group: 'Consumer Electronics', riskLevel: 'LOW' },
];
