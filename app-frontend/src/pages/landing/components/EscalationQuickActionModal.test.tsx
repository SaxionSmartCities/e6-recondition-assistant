import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import EscalationQuickActionModal from './EscalationQuickActionModal';
import { escalatedJob } from '../test/dashboard-fixtures';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('EscalationQuickActionModal', () => {
  const item = escalatedJob();

  it('renders escalation details and the workflow review decisions', () => {
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={vi.fn()} onSubmit={vi.fn()} canResolve />,
    );
    expect(screen.getByText('Escalation Review')).toBeInTheDocument();
    expect(screen.getByText('884')).toBeInTheDocument();
    expect(screen.getByText('Safety gate failed')).toBeInTheDocument();
    expect(screen.getByText('Insulation resistance above 2 MΩ')).toBeInTheDocument();
    expect(screen.getByText(/Rule ID: insulation/)).toBeInTheDocument();
    for (const name of [/Resume/, /Repair/, /Scrap device/, /Terminate job/])
      expect(screen.getByRole('radio', { name })).toBeInTheDocument();
  });

  it('falls back to the section when the server reports no escalation details', () => {
    renderWithTheme(
      <EscalationQuickActionModal opened item={{ ...item, escalation: null }} onClose={vi.fn()} onSubmit={vi.fn()} />,
    );
    expect(screen.getByText('Cause unavailable')).toBeInTheDocument();
    expect(screen.getAllByText(/Electrical safety/).length).toBeGreaterThan(0);
  });

  it('requires a justification before submitting', async () => {
    const onSubmit = vi.fn();
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={vi.fn()} onSubmit={onSubmit} canResolve />,
    );
    fireEvent.change(screen.getByLabelText(/Justification/), { target: { value: '   ' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: /Apply review decision/i })));
    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByText(/Enter a justification/i)).toBeInTheDocument();
  });

  it('submits a review request with the job revision and closes', async () => {
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    const onClose = vi.fn();
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={onClose} onSubmit={onSubmit} canResolve />,
    );
    fireEvent.click(screen.getByRole('radio', { name: /Repair/ }));
    fireEvent.change(screen.getByLabelText(/Justification/), { target: { value: '  Replace mains cable  ' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: /Apply review decision/i })));
    expect(onSubmit).toHaveBeenCalledWith(884, {
      revision: 4,
      decision: 'REPAIR',
      justification: 'Replace mains cable',
    });
    expect(onClose).toHaveBeenCalled();
  });

  it('explains final evidence for scrap and terminate decisions', () => {
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={vi.fn()} onSubmit={vi.fn()} canResolve />,
    );
    expect(screen.queryByText(/Final photos are added on the job page/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('radio', { name: /Scrap device/ }));
    expect(screen.getByText(/Final photos are added on the job page/)).toBeInTheDocument();
  });

  it.each([
    [409, /no longer current/],
    [403, /cannot resolve this escalation/],
    [404, /job was not found/],
    [401, /session has expired/],
    [undefined, /could not be confirmed/],
  ])('keeps the input and explains a %s failure', async (status, message) => {
    const error = status ? { isAxiosError: true, response: { status } } : new Error('network');
    const onSubmit = vi.fn().mockRejectedValue(error);
    const onClose = vi.fn();
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={onClose} onSubmit={onSubmit} canResolve />,
    );
    const input = screen.getByLabelText(/Justification/);
    fireEvent.change(input, { target: { value: 'Checked' } });
    await act(async () => fireEvent.click(screen.getByRole('button', { name: /Apply review decision/i })));
    expect(screen.getByText(message)).toBeInTheDocument();
    expect(input).toHaveValue('Checked');
    expect(onClose).not.toHaveBeenCalled();
  });

  it('shows details without resolution controls for operators and opens the job', () => {
    const onOpenJob = vi.fn();
    renderWithTheme(
      <EscalationQuickActionModal opened item={item} onClose={vi.fn()} onSubmit={vi.fn()} onOpenJob={onOpenJob} />,
    );
    expect(screen.getByText(/Only a technician, supervisor or administrator/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Apply review decision/i })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Open job/i }));
    expect(onOpenJob).toHaveBeenCalledWith(item);
  });
});
