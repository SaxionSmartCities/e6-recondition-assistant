import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import { WorkflowCompletionCard } from './WorkflowCompletionCard';
import { theme } from '../../../theme/theme';

describe('WorkflowCompletionCard', () => {
  const baseState: WorkflowJobState = {
    jobId: 42,
    revision: 3,
    lifecycle: 'COMPLETED',
    configurationPayloadId: 1,
    history: [
      { id: 1, type: 'START', outcomes: [] },
      { id: 2, type: 'RULE_EXECUTION', outcomes: [] },
    ],
  };

  const renderCard = (state: WorkflowJobState) =>
    render(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowCompletionCard state={state} />
        </MemoryRouter>
      </MantineProvider>,
    );

  it('renders nothing when lifecycle is not terminal', () => {
    const { rerender } = renderCard({ ...baseState, lifecycle: 'IN_PROGRESS' });
    expect(screen.queryByTestId('workflow-completion-card')).not.toBeInTheDocument();

    rerender(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowCompletionCard state={{ ...baseState, lifecycle: 'ON_HOLD' }} />
        </MemoryRouter>
      </MantineProvider>,
    );
    expect(screen.queryByTestId('workflow-completion-card')).not.toBeInTheDocument();

    rerender(
      <MantineProvider theme={theme}>
        <MemoryRouter>
          <WorkflowCompletionCard state={{ ...baseState, lifecycle: 'ESCALATED' }} />
        </MemoryRouter>
      </MantineProvider>,
    );
    expect(screen.queryByTestId('workflow-completion-card')).not.toBeInTheDocument();
  });

  it('renders completed state with correct title, status badge, metrics, and action links', () => {
    renderCard(baseState);

    expect(
      screen.getByRole('heading', { name: /Device Reconditioning Complete/i }),
    ).toBeInTheDocument();
    expect(screen.getByText('Job 42')).toBeInTheDocument();
    expect(screen.getByText('COMPLETED')).toBeInTheDocument();
    expect(screen.getByText(/2 events recorded/i)).toBeInTheDocument();

    const intakeBtn = screen.getByRole('link', { name: /Intake Next Device/i });
    expect(intakeBtn).toHaveAttribute('href', '/workflow-jobs');

    const backBtn = screen.getByRole('link', { name: /Back to Job Queue/i });
    expect(backBtn).toHaveAttribute('href', '/');
  });

  it('renders scrapped outcome correctly', () => {
    renderCard({ ...baseState, lifecycle: 'SCRAPPED' });

    expect(screen.getByRole('heading', { name: /Device Scrapped/i })).toBeInTheDocument();
    expect(screen.getByText('SCRAPPED')).toBeInTheDocument();
  });

  it('renders terminated outcome with justification note', () => {
    const terminatedState: WorkflowJobState = {
      ...baseState,
      lifecycle: 'TERMINATED',
      history: [
        { id: 1, type: 'START', outcomes: [] },
        {
          id: 2,
          type: 'REVIEW',
          outcomes: [],
          review: {
            cursor: { occurrenceId: 's1', ruleId: 'r1' },
            decision: 'TERMINATE',
            priority: 'NORMAL',
            issuer: 'user-1',
            subject: 'user-2',
            justification: 'Device casing cracked beyond repair',
          },
        },
      ],
    };

    renderCard(terminatedState);

    expect(screen.getByRole('heading', { name: /Workflow Terminated/i })).toBeInTheDocument();
    expect(screen.getByText('TERMINATED')).toBeInTheDocument();
    expect(screen.getByText('Device casing cracked beyond repair')).toBeInTheDocument();
  });

  it('renders failed outcome correctly', () => {
    renderCard({ ...baseState, lifecycle: 'FAILED' });

    expect(screen.getByRole('heading', { name: /Workflow Failed/i })).toBeInTheDocument();
    expect(screen.getByText('FAILED')).toBeInTheDocument();
  });
});
