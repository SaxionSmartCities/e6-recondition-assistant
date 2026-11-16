import { EscalationDecision, JobStatus } from '@api/model';

export type UserRoleType = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR' | 'ADMIN';

export type RolePerspective = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR';

export interface UNUCategoryOption {
  code: string;
  name: string;
  group: string;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
}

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
  status: JobStatus;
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
