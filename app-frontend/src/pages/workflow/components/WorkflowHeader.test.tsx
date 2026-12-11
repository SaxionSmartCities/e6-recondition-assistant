import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { WorkflowHeader } from './WorkflowHeader';
import { theme } from '../../../theme/theme';

const sampleState: WorkflowJobState = {
  jobId: 42,
  revision: 3,
  lifecycle: 'IN_PROGRESS',
  configurationPayloadId: 1,
  history: [],
};

describe('WorkflowHeader', () => {
  it('renders job ID, status badge, and invokes reload callback', () => {
    const onReload = vi.fn();
    render(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowHeader jobId={42} state={sampleState} busy={false} onReload={onReload} />
        </MemoryRouter>
      </MantineProvider>
    );

    expect(screen.getByText('Job 42')).toBeInTheDocument();
    expect(screen.getByText('Status: IN_PROGRESS')).toBeInTheDocument();

    const reloadBtn = screen.getByRole('button', { name: 'Reload workflow' });
    expect(reloadBtn).toBeEnabled();
    fireEvent.click(reloadBtn);
    expect(onReload).toHaveBeenCalledTimes(1);
  });

  it('renders loading status when busy is true', () => {
    render(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowHeader jobId={42} state={sampleState} busy={true} onReload={vi.fn()} />
        </MemoryRouter>
      </MantineProvider>
    );

    expect(screen.getByRole('status')).toHaveTextContent('Loading…');
    expect(screen.getByRole('button', { name: 'Reload workflow' })).toBeDisabled();
  });
});
