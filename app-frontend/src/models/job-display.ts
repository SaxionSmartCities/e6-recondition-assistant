export interface CurrentSection {
  currentSectionKey?: string | null;
  currentSection?: string | null;
}

export function sectionLabel(section: CurrentSection): string {
  return section.currentSection || section.currentSectionKey || '—';
}

export function statusLabel(status?: string | null): string {
  return status?.replaceAll('_', ' ') || '—';
}
