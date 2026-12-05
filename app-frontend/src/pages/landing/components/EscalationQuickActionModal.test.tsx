import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import EscalationQuickActionModal from './EscalationQuickActionModal';
import type { EscalationQueueItem } from '../../../models/landing';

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
        canResolve
      />,
    );

    expect(screen.getByText('Supervisor Escalation Review')).toBeInTheDocument();
    expect(screen.getByText('JOB-2026-0884')).toBeInTheDocument();
    expect(screen.getByText(/Insulation resistance below 2 MΩ threshold/i)).toBeInTheDocument();
    expect(screen.getByText(/Unlock & Resume Workflow/i)).toBeInTheDocument();
    expect(screen.queryByRole('radio', { name: /Route to Technical Repair Workbench/i })).not.toBeInTheDocument();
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
        canResolve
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
        canResolve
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

  it('shows escalation details without resolution controls for operators', () => {
    renderWithTheme(<EscalationQuickActionModal opened item={mockItem} onClose={vi.fn()} onSubmit={vi.fn()} />);
    expect(screen.getByText(/Only a technician, supervisor or administrator/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Confirm & Apply/i })).not.toBeInTheDocument();
    expect(screen.getByText(/Insulation resistance below/i)).toBeInTheDocument();
  });

  it('submits retry with trimmed justification and preserves it when the request fails', async () => {
    const submit = vi.fn().mockRejectedValue(new Error('network error'));
    const close = vi.fn();
    renderWithTheme(<EscalationQuickActionModal opened item={mockItem} onClose={close} onSubmit={submit} canResolve />);
    fireEvent.click(screen.getByRole('radio', { name: /Retry failed step/i }));
    const input = screen.getByPlaceholderText(/Document technical reasoning/i);
    fireEvent.change(input, { target: { value: '  Repaired connector  ' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: /Confirm & Apply/i })));
    expect(submit).toHaveBeenCalledWith(expect.objectContaining({ decision: 'RETRY_STEP', justificationText: 'Repaired connector' }));
    expect(screen.getByText(/check the job status before trying again/i)).toBeInTheDocument();
    expect(input).toHaveValue('  Repaired connector  ');
    expect(close).not.toHaveBeenCalled();
  });

  it('rejects short justification', async () => {
    const submit = vi.fn();
    renderWithTheme(<EscalationQuickActionModal opened item={mockItem} onClose={vi.fn()} onSubmit={submit} canResolve />);
    fireEvent.change(screen.getByPlaceholderText(/Document technical reasoning/i), { target: { value: ' ab ' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: /Confirm & Apply/i })));
    expect(submit).not.toHaveBeenCalled();
    expect(screen.getByText(/min 5 characters/i)).toBeInTheDocument();
  });
});
