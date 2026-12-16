import type { RuleType } from '@api/model';

export function ruleTypeForPhase(phaseType: string | undefined): RuleType | undefined {
  switch (phaseType) {
    case 'SAFETY_CHECK':
      return 'SAFETY_GATE';
    case 'INSPECTION':
      return 'INSPECTION_POINT';
    case 'ACTION':
      return 'APPROVED_ACTION';
    default:
      return undefined;
  }
}

export function phaseColor(phase?: string | null): string {
  switch (phase) {
    case 'SAFETY_CHECK':
      return 'orange';
    case 'INSPECTION':
      return 'blue';
    case 'ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}

export function ruleTypeColor(type?: string | null): string {
  switch (type) {
    case 'SAFETY_GATE':
      return 'red';
    case 'INSPECTION_POINT':
      return 'blue';
    case 'APPROVED_ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}
