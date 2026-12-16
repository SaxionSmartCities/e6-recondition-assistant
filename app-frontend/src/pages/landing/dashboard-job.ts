import type { JobStatus, WorkflowDashboardJob } from '@api/model';

const CLOSED_STATUSES: ReadonlySet<string> = new Set<JobStatus>([
  'COMPLETED',
  'SCRAPPED',
  'TERMINATED',
  'FAILED',
]);

export const STATUS_COLORS: Record<string, string> = {
  IN_PROGRESS: 'brand',
  ESCALATED: 'danger',
  ON_HOLD: 'secondary',
  IN_REPAIR: 'warning',
  REPAIRED: 'brand',
  REPAIR: 'warning',
  TECH_REVIEW: 'secondary',
  PENDING_EVIDENCE: 'warning',
  COMPLETED: 'teal',
  SCRAPPED: 'gray',
  TERMINATED: 'gray',
  FAILED: 'danger',
};

export function isClosed(status: string): boolean {
  return CLOSED_STATUSES.has(status);
}

export function isTechReviewJob(job: WorkflowDashboardJob): boolean {
  return (
    job.status === 'REPAIR' ||
    job.status === 'IN_REPAIR' ||
    job.status === 'TECH_REVIEW' ||
    (job.status === 'ESCALATED' && job.escalation?.cause === 'TECH_REVIEW')
  );
}

export function statusColor(status: string): string {
  return STATUS_COLORS[status as JobStatus] ?? 'gray';
}

export function statusLabel(status?: string | null): string {
  return status?.replaceAll('_', ' ') || '—';
}

/** Minutes from creation until now, or until the last activity of a closed job. */
export function elapsedMinutes(job: WorkflowDashboardJob, now: number = Date.now()): number | null {
  const start = Date.parse(job.createdAt);
  const end = isClosed(job.status) ? Date.parse(job.lastActivityAt) : now;
  if (Number.isNaN(start) || Number.isNaN(end)) return null;
  return Math.max(0, Math.floor((end - start) / 60000));
}

export function formatElapsed(minutes: number | null): string {
  if (minutes == null) return '—';
  if (minutes < 60) return `${minutes}m`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}h ${minutes % 60}m`;
  return `${Math.floor(hours / 24)}d ${hours % 24}h`;
}

/** UNU keys are shown zero-padded to four digits. */
export function familyLabel(deviceFamilyId?: number | null): string {
  return deviceFamilyId == null ? '—' : String(deviceFamilyId).padStart(4, '0');
}

export function sectionLabel(job: WorkflowDashboardJob): string {
  return job.currentSectionName || job.currentSectionKey || '—';
}

export function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

export function matchesSearch(
  job: WorkflowDashboardJob,
  query: string,
  deviceTypeName?: string | null,
  deviceFamilyName?: string | null,
): boolean {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  return [
    String(job.jobId),
    job.deviceIdentifier,
    String(job.deviceTypeId),
    deviceTypeName,
    familyLabel(job.deviceFamilyId),
    deviceFamilyName,
    job.currentSectionKey,
    job.currentSectionName,
    job.operatorDisplayName,
    job.escalation?.ruleDisplayName,
    job.escalation?.ruleId,
  ].some((value) => value?.toLowerCase().includes(q));
}
