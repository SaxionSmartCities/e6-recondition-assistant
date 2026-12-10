import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { SafetyHandlingBanner } from './SafetyHandlingBanner';
import { theme } from '../../../theme/theme';

const baseState: WorkflowJobState = {
  jobId: 10,
  revision: 1,
  lifecycle: 'IN_PROGRESS',
  configurationPayloadId: 1,
  history: [],
};

describe('SafetyHandlingBanner', () => {
  it('renders handling instructions with alert role', () => {
    const stateWithHandling: WorkflowJobState = {
      ...baseState,
      handlingInstructions: 'Wear ESD strap and safety goggles at all times.',
    };

    render(
      <MantineProvider theme={theme}>
        <SafetyHandlingBanner jobId={10} state={stateWithHandling} urgent={false} technicians={null} />
      </MantineProvider>
    );

    expect(screen.getByRole('alert')).toHaveTextContent(/Wear ESD strap and safety goggles at all times./);
  });

  it('renders urgent technician guidance and list of technicians when urgent is true', () => {
    const escalatedState: WorkflowJobState = {
      ...baseState,
      lifecycle: 'ESCALATED',
      escalationPriority: 'URGENT',
    };

    render(
      <MantineProvider theme={theme}>
        <SafetyHandlingBanner
          jobId={10}
          state={escalatedState}
          urgent={true}
          technicians={{ jobId: 10, status: 'loaded', names: ['Alice Johnson', 'Bob Smith'] }}
        />
      </MantineProvider>
    );

    expect(screen.getByText('Alice Johnson')).toBeInTheDocument();
    expect(screen.getByText('Bob Smith')).toBeInTheDocument();
  });
});
