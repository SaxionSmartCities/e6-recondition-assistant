import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { EvidenceCorrectionModal } from './EvidenceCorrectionModal';
import { theme } from '../../theme/theme';
import type { WorkflowEvidenceAssociation, WorkflowEvidenceHistoryItem } from '@api/model';

const wrapper = ({ children }: { children: ReactNode }) => (
  <MantineProvider theme={theme}>{children}</MantineProvider>
);

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
});

const sampleAssociation: WorkflowEvidenceAssociation = {
  evidenceId: 'e-curr',
  jobId: 1,
  eventId: 10,
  context: 'DEFECT',
  filePath: '/defect.png',
  contentType: 'image/png',
  sha256: 'hash',
  size: 2048,
  actorIssuer: 'https://auth.example.test',
  actorSubject: 'sub-user-1',
  actorDisplayName: 'Bob Operator',
  recordedAt: '2026-12-14 12:00',
};

const sampleItem: WorkflowEvidenceHistoryItem = {
  original: sampleAssociation,
  current: sampleAssociation,
  corrections: [],
};

it('does not render dialog content when opened is false or item is null', () => {
  const { rerender } = render(
    <EvidenceCorrectionModal
      opened={false}
      onClose={vi.fn()}
      item={sampleItem}
      onSubmit={vi.fn()}
    />,
    { wrapper }
  );
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

  rerender(
    <EvidenceCorrectionModal
      opened={true}
      onClose={vi.fn()}
      item={null}
      onSubmit={vi.fn()}
    />
  );
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});

it('renders correction modal with current photo details and validates required fields', async () => {
  const onSubmit = vi.fn();
  const onClose = vi.fn();

  render(
    <EvidenceCorrectionModal
      opened={true}
      onClose={onClose}
      item={sampleItem}
      onSubmit={onSubmit}
    />,
    { wrapper }
  );

  expect(screen.getByRole('dialog')).toBeInTheDocument();
  expect(screen.getByText(/Correct photo — Defect/)).toBeInTheDocument();
  expect(screen.getByText('Bob Operator')).toBeInTheDocument();

  const submitButton = screen.getByRole('button', { name: 'Submit correction' });
  expect(submitButton).toBeDisabled();

  const file = new File(['image-bytes'], 'replacement.jpg', { type: 'image/jpeg' });
  fireEvent.change(screen.getByLabelText('Choose or capture photos'), {
    target: { files: [file] },
  });
  expect(submitButton).toBeDisabled();

  const reasonInput = screen.getByLabelText('Correction reason');
  fireEvent.change(reasonInput, { target: { value: '   ' } });
  expect(submitButton).toBeDisabled();

  fireEvent.change(reasonInput, { target: { value: '  Better camera angle  ' } });
  expect(submitButton).toBeEnabled();

  fireEvent.click(submitButton);
  expect(onSubmit).toHaveBeenCalledTimes(1);
  expect(onSubmit).toHaveBeenCalledWith({
    photo: expect.objectContaining({ file }),
    reason: 'Better camera angle',
    item: sampleItem,
  });

  const cancelButton = screen.getByRole('button', { name: 'Cancel' });
  fireEvent.click(cancelButton);
  expect(onClose).toHaveBeenCalledTimes(1);
});

it('disables actions when busy or disabled', () => {
  const { rerender } = render(
    <EvidenceCorrectionModal
      opened={true}
      onClose={vi.fn()}
      item={sampleItem}
      busy={true}
      onSubmit={vi.fn()}
    />,
    { wrapper }
  );

  expect(screen.getByRole('button', { name: 'Cancel' })).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Submit correction' })).toBeDisabled();

  rerender(
    <EvidenceCorrectionModal
      opened={true}
      onClose={vi.fn()}
      item={sampleItem}
      disabled={true}
      onSubmit={vi.fn()}
    />
  );
  expect(screen.getByRole('button', { name: 'Submit correction' })).toBeDisabled();
});

it('clears form state when reopened with a new item', () => {
  const otherItem: WorkflowEvidenceHistoryItem = {
    original: { ...sampleAssociation, evidenceId: 'e-2', context: 'FINAL' },
    current: { ...sampleAssociation, evidenceId: 'e-2', context: 'FINAL' },
    corrections: [],
  };

  const { rerender } = render(
    <EvidenceCorrectionModal
      opened={true}
      onClose={vi.fn()}
      item={sampleItem}
      onSubmit={vi.fn()}
    />,
    { wrapper }
  );

  fireEvent.change(screen.getByLabelText('Correction reason'), {
    target: { value: 'Some reason' },
  });
  expect(screen.getByLabelText('Correction reason')).toHaveValue('Some reason');

  rerender(
    <EvidenceCorrectionModal
      opened={true}
      onClose={vi.fn()}
      item={otherItem}
      onSubmit={vi.fn()}
    />
  );

  expect(screen.getByLabelText('Correction reason')).toHaveValue('');
});
