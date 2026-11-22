import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import EscalationQuickActionModal from './EscalationQuickActionModal';
import type { EscalationQueueItem } from '@api/model';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('EscalationQuickActionModal', () => {
  const mockItem: EscalationQueueItem = {
    jobId: 'JOB-2026-0884',
    deviceId: 'DEV-VAC-8812',
    unuCategory: '0204',
    unuCategoryName: 'Vacuum Cleaners',
    currentSection: 'electrical-safety',
    status: 'ESCALATED',
    assignedOperator: 'op_maria',
    startedAt: '2026-11-11T11:15:00Z',
    lastUpdated: '2026-11-11T14:10:00Z',
    escalatedAt: '2026-11-11T14:10:00Z',
    escalationReason: 'Insulation resistance below 2 MΩ threshold',
    failedRuleId: 'RULE-ELEC-INSUL-01',
    severity: 'HIGH',
  };

  it('renders defect details and override resolution options', () => {
    renderWithTheme(
      <EscalationQuickActionModal
        opened={true}
        item={mockItem}
        onClose={vi.fn()}
        onSubmit={vi.fn()}
      />,
    );

    expect(screen.getByText('Supervisor Escalation Review')).toBeInTheDocument();
    expect(screen.getByText('JOB-2026-0884')).toBeInTheDocument();
    expect(screen.getByText(/Insulation resistance below 2 MΩ threshold/i)).toBeInTheDocument();
    expect(screen.getByText(/Unlock & Resume Workflow/i)).toBeInTheDocument();
  });

  it('does not invent severity or reason when the server omits them', () => {
    renderWithTheme(
      <EscalationQuickActionModal opened item={{ ...mockItem, severity: undefined, escalationReason: null as unknown as string }} onClose={vi.fn()} onSubmit={vi.fn()} />,
    );
    expect(screen.getByText('Severity unavailable')).toBeInTheDocument();
    expect(screen.getByText('Reason unavailable')).toBeInTheDocument();
  });

  it('validates mandatory justification before submitting', async () => {
    const handleSubmit = vi.fn();

    renderWithTheme(
      <EscalationQuickActionModal
        opened={true}
        item={mockItem}
        onClose={vi.fn()}
        onSubmit={handleSubmit}
      />,
    );

    const submitBtn = screen.getByRole('button', { name: /Confirm & Apply Resolution/i });
    await act(async () => {
      fireEvent.click(submitBtn);
    });

    expect(handleSubmit).not.toHaveBeenCalled();
    expect(
      screen.getByText(/A written justification.*is mandatory/i),
    ).toBeInTheDocument();
  });

  it('submits resolution request when valid justification is entered', async () => {
    const handleSubmit = vi.fn().mockResolvedValue(undefined);
    const handleClose = vi.fn();

    renderWithTheme(
      <EscalationQuickActionModal
        opened={true}
        item={mockItem}
        onClose={handleClose}
        onSubmit={handleSubmit}
        supervisorId={12}
      />,
    );

    const justificationInput = screen.getByPlaceholderText(
      /Document technical reasoning, replacement part verification/i,
    );
    fireEvent.change(justificationInput, {
      target: {
        value: 'Tested and verified insulation with secondary multimeter. Passed safety margin.',
      },
    });

    const submitBtn = screen.getByRole('button', { name: /Confirm & Apply Resolution/i });
    await act(async () => {
      fireEvent.click(submitBtn);
    });

    expect(handleSubmit).toHaveBeenCalledWith({
      jobId: 'JOB-2026-0884',
      decision: 'UNLOCK_AND_PROCEED',
      justificationText:
        'Tested and verified insulation with secondary multimeter. Passed safety margin.',
      supervisorId: 12,
    });
  });
});
