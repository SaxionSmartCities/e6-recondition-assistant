import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { EvidenceThumbnail, getPhotoUrl } from './EvidenceThumbnail';
import { theme } from '../../theme/theme';
import type { WorkflowEvidenceAssociation } from '@api/model';

const wrapper = ({ children }: { children: ReactNode }) => <MantineProvider theme={theme}>{children}</MantineProvider>;

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
});

const baseItem: WorkflowEvidenceAssociation = {
  evidenceId: 'e-1',
  jobId: 1,
  eventId: 10,
  context: 'DEFECT',
  filePath: '/storage/defect1.jpg',
  contentType: 'image/jpeg',
  sha256: 'abc',
  size: 1024,
  actorIssuer: 'https://auth.example.test/realms/e6',
  actorSubject: 'sub-operator-1',
  actorDisplayName: 'Alice Operator',
  recordedAt: '2026-12-14 10:00',
};

it('constructs photo URL using VITE_FILE_SYSTEM_URL prefix', () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/uploads/');
  expect(getPhotoUrl('/photo.png')).toBe('https://files.example.test/uploads/photo.png');
  expect(getPhotoUrl('photo.png')).toBe('https://files.example.test/uploads/photo.png');
});

it('renders thumbnail with actor display name and formatted date without direct photo link', () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/uploads/');
  render(<EvidenceThumbnail item={baseItem} />, { wrapper });

  expect(screen.getByText('Alice Operator')).toBeInTheDocument();
  expect(screen.queryByText('sub-operator-1')).not.toBeInTheDocument();
  expect(screen.queryByRole('link', { name: 'Open photo' })).not.toBeInTheDocument();
  expect(screen.queryByRole('link')).not.toBeInTheDocument();
  const formattedDate = new Date(baseItem.recordedAt).toLocaleString('en', {
    dateStyle: 'medium',
    timeStyle: 'short',
  });
  expect(screen.getByText(formattedDate)).toBeInTheDocument();
});

it('falls back to actorSubject when actorDisplayName is null or undefined', () => {
  const itemWithoutDisplayName = { ...baseItem, actorDisplayName: null };
  render(<EvidenceThumbnail item={itemWithoutDisplayName} />, { wrapper });

  expect(screen.getByText('sub-operator-1')).toBeInTheDocument();
});

it('displays badgeText when provided', () => {
  render(<EvidenceThumbnail item={baseItem} badgeText="Original" badgeColor="gray" />, { wrapper });

  expect(screen.getByText('Original')).toBeInTheDocument();
});

it('invokes onPreview callback with photo details when thumbnail is clicked', () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/uploads/');
  const onPreview = vi.fn();
  render(<EvidenceThumbnail item={baseItem} onPreview={onPreview} />, { wrapper });

  const button = screen.getByRole('button', { name: /Defect - Alice Operator/i });
  fireEvent.click(button);

  expect(onPreview).toHaveBeenCalledTimes(1);
  expect(onPreview).toHaveBeenCalledWith({
    url: 'https://files.example.test/uploads/storage/defect1.jpg',
    label: 'Defect',
    details: 'Alice Operator — 2026-12-14 10:00',
  });
});
