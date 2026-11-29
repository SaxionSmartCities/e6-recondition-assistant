export type UserRoleType = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR' | 'ADMIN';

export type RolePerspective = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR';

export type JobStatusType =
  | 'INTAKE'
  | 'IN_PROGRESS'
  | 'SAFETY_GATE'
  | 'ESCALATED'
  | 'TECH_REVIEW'
  | 'COMPLETED'
  | 'SCRAPPED';

export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export interface UNUCategoryOption {
  code: string;
  name: string;
  group: string;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
}

export interface JobQueueItem {
  jobId: string;
  deviceId: string;
  unuCategory: string;
  unuCategoryName: string;
  currentSection: string;
  status: JobStatusType;
  assignedOperator: string;
  startedAt: string;
  lastUpdated: string;
  escalationReason?: string;
  thumbnailUrl?: string;
  elapsedMinutes?: number;
}

export interface EscalationQueueItem extends JobQueueItem {
  escalationReason: string;
  escalatedAt: string;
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

export type EscalationDecision = 'UNLOCK_RESUME' | 'ROUTE_TECHNICIAN' | 'SCRAP_RECYCLE';

export interface EscalationResolutionRequest {
  jobId: string;
  decision: EscalationDecision;
  justification: string;
  supervisorId: string;
}

export interface IntakeJobRequest {
  deviceId: string;
  unuCategory: string;
  operatorId?: string;
  notes?: string;
}

export interface IntakeJobResponse {
  jobId: string;
  status: JobStatusType;
  startedAt: string;
  message?: string;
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
