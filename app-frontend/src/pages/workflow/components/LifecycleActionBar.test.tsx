import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { LifecycleActionBar } from './LifecycleActionBar';
import { theme } from '../../../theme/theme';

const sampleState: WorkflowJobState = {
  jobId: 101,
  revision: 1,
  lifecycle: 'IN_PROGRESS',
  configurationPayloadId: 1,
  cursor: { occurrenceId: '1', ruleId: '1' },
  history: [],
};

describe('LifecycleActionBar', () => {
  it('renders actions in a unified row and hides justification until Terminate is pressed', () => {
    const onCommand = vi.fn();
    const onJustificationChange = vi.fn();

    render(
      <MantineProvider theme={theme}>
        <LifecycleActionBar
          state={sampleState}
          canGoBack={true}
          canHandover={true}
          canReview={true}
          busy={false}
          blocked={false}
          terminationJustification=""
          onTerminationJustificationChange={onJustificationChange}
          onCommand={onCommand}
        />
      </MantineProvider>
    );

    // Initial state: action buttons are in one row and termination justification is not shown
    expect(screen.getByRole('button', { name: 'Go back' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Request technician review' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Put on hold' })).toBeEnabled();
    const terminateBtn = screen.getByRole('button', { name: 'Terminate job' });
    expect(terminateBtn).toBeEnabled();

    // Justification textarea and confirm button should not be open
    expect(screen.queryByLabelText('Termination justification')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Confirm termination' })).not.toBeInTheDocument();

    // Clicking 'Terminate job' reveals the justification panel
    fireEvent.click(terminateBtn);
    expect(screen.getByLabelText('Termination justification')).toBeInTheDocument();
    const confirmBtn = screen.getByRole('button', { name: 'Confirm termination' });
    expect(confirmBtn).toBeDisabled();

    // Clicking cancel closes the panel
    const cancelBtn = screen.getByRole('button', { name: 'Cancel' });
    fireEvent.click(cancelBtn);
    expect(onJustificationChange).toHaveBeenCalledWith('');
  });

  it('enables confirm termination when justification is provided and invokes command', async () => {
    const onCommand = vi.fn();
    const onJustificationChange = vi.fn();

    const { rerender } = render(
      <MantineProvider theme={theme}>
        <LifecycleActionBar
          state={sampleState}
          canGoBack={false}
          canHandover={true}
          canReview={true}
          busy={false}
          blocked={false}
          terminationJustification=""
          onTerminationJustificationChange={onJustificationChange}
          onCommand={onCommand}
        />
      </MantineProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Terminate job' }));
    const textarea = screen.getByLabelText('Termination justification');
    fireEvent.change(textarea, { target: { value: 'Device irreparably damaged' } });
    expect(onJustificationChange).toHaveBeenCalledWith('Device irreparably damaged');

    // Rerender with the justification prop set
    rerender(
      <MantineProvider theme={theme}>
        <LifecycleActionBar
          state={sampleState}
          canGoBack={false}
          canHandover={true}
          canReview={true}
          busy={false}
          blocked={false}
          terminationJustification="Device irreparably damaged"
          onTerminationJustificationChange={onJustificationChange}
          onCommand={onCommand}
        />
      </MantineProvider>
    );

    const confirmBtn = screen.getByRole('button', { name: 'Confirm termination' });
    expect(confirmBtn).toBeEnabled();
    await act(async () => {
      fireEvent.click(confirmBtn);
    });
    expect(onCommand).toHaveBeenCalledWith('TERMINATE');
  });

  it('renders reopen action for completed jobs', () => {
    const onCommand = vi.fn();
    const completedState: WorkflowJobState = {
      ...sampleState,
      lifecycle: 'COMPLETED',
    };

    render(
      <MantineProvider theme={theme}>
        <LifecycleActionBar
          state={completedState}
          canGoBack={false}
          canHandover={false}
          canReview={true}
          busy={false}
          blocked={false}
          terminationJustification=""
          onTerminationJustificationChange={vi.fn()}
          onCommand={onCommand}
        />
      </MantineProvider>
    );

    const reopenBtn = screen.getByRole('button', { name: 'Reopen job' });
    expect(reopenBtn).toBeEnabled();
    fireEvent.click(reopenBtn);
    expect(onCommand).toHaveBeenCalledWith('UNDO');
  });
});
