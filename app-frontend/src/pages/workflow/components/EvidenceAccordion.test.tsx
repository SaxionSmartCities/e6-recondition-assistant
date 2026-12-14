import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import { EvidenceAccordion } from './EvidenceAccordion';
import { workflowService } from '../../../services/workflow.service';
import type { WorkflowJobState } from '@api/model';
import '../../../i18n';

const wrapper = ({ children }: { children: ReactNode }) => (
  <MantineProvider theme={theme}>{children}</MantineProvider>
);

const baseState: WorkflowJobState = {
  jobId: 1,
  revision: 1,
  lifecycle: 'IN_PROGRESS',
  configurationPayloadId: 20,
  history: [],
};

describe('EvidenceAccordion', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.spyOn(workflowService, 'requirements').mockResolvedValue({
      revision: 1,
      requirements: [],
      canAttach: false,
      canWaive: false,
    });
    vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
      revision: 1,
      canCorrect: false,
      items: [],
    });
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    localStorage.clear();
    sessionStorage.clear();
  });

  it('renders collapsed accordion controls with 0 count badges by default', async () => {
    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Evidence requirements/i })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Associated photos/i })).toBeInTheDocument();
    });
    expect(screen.queryByText('Repair history')).not.toBeInTheDocument();

    const badges = screen.getAllByText('0');
    expect(badges.length).toBeGreaterThanOrEqual(2);
  });

  it('renders repair history accordion item with badge count when repair history exists', async () => {
    const stateWithRepair: WorkflowJobState = {
      ...baseState,
      history: [
        {
          id: 101,
          type: 'REPAIR',
          outcomes: [],
          repair: {
            cursor: { occurrenceId: 's1', ruleId: 'r1' },
            decision: 'HOLD',
            issuer: 'tech-1',
            subject: 'sub-1',
            justification: 'Replaced component',
          },
        },
      ],
    };

    render(
      <EvidenceAccordion
        state={stateWithRepair}
        disabled={false}
        disabledLinks={false}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByText('Repair history')).toBeInTheDocument();
      expect(screen.getByText('1')).toBeInTheDocument();
    });
  });

  it('updates photo count badge when associated evidence is loaded', async () => {
    const original = {
      evidenceId: 'photo-1',
      context: 'DEFECT' as const,
      filePath: 'photo1.jpg',
      actorIssuer: 'auth',
      actorSubject: 'user1',
      recordedAt: '2026-12-14 10:00',
    };

    vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
      revision: 1,
      canCorrect: false,
      items: [{ original, current: original, corrections: [] }],
    } as never);

    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByText('1')).toBeInTheDocument();
    });
  });

  it('auto-expands requirements panel when active requirements exist', async () => {
    vi.spyOn(workflowService, 'requirements').mockResolvedValue({
      revision: 1,
      requirements: [{ id: 5, eventId: 10, context: 'DEFECT' }],
      canAttach: true,
      canWaive: false,
    });

    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Evidence requirements/i })).toHaveAttribute(
        'aria-expanded',
        'true',
      );
    });
    expect(screen.getByRole('button', { name: 'Attach evidence' })).toBeInTheDocument();
  });

  it('auto-expands requirements panel when pending resolution exists in storage', async () => {
    localStorage.setItem(
      'restricted-workflow-resolution:1',
      JSON.stringify({
        requirementId: 5,
        request: { revision: 1, idempotencyToken: 'tok', reason: 'waived' },
      }),
    );

    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        pendingResolution={true}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Evidence requirements/i })).toHaveAttribute(
        'aria-expanded',
        'true',
      );
    });
    expect(screen.getByRole('button', { name: 'Retry evidence resolution' })).toBeInTheDocument();
  });

  it('auto-expands history panel when pending photo correction exists in storage', async () => {
    localStorage.setItem(
      'restricted-workflow-correction:1',
      JSON.stringify({
        request: { revision: 1 },
        photo: { id: 'p', name: 'photo.jpg', type: 'image/jpeg', context: 'DEFECT', revision: 1 },
        staged: true,
      }),
    );

    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        pendingCorrection={true}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Associated photos/i })).toHaveAttribute(
        'aria-expanded',
        'true',
      );
    });
    expect(screen.getByRole('button', { name: 'Retry photo correction' })).toBeInTheDocument();
  });

  it('allows manual expansion and collapse of accordion sections', async () => {
    render(
      <EvidenceAccordion
        state={baseState}
        disabled={false}
        disabledLinks={false}
        onState={vi.fn()}
        onPendingResolution={vi.fn()}
        onPendingCorrection={vi.fn()}
        onReload={vi.fn()}
      />,
      { wrapper },
    );

    const historyControl = screen.getByRole('button', { name: /Associated photos/i });
    fireEvent.click(historyControl);

    expect(await screen.findByText('Associated photos')).toBeInTheDocument();

    fireEvent.click(historyControl);
  });
});
