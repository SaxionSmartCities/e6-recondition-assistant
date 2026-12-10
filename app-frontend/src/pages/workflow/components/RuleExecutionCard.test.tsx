import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import type { WorkflowJobState } from '@api/model';
import type { WorkflowPayload } from '../../../services/workflow.service';
import { RuleExecutionCard } from './RuleExecutionCard';
import { theme } from '../../../theme/theme';

const state: WorkflowJobState = {
  jobId: 1,
  revision: 1,
  lifecycle: 'IN_PROGRESS',
  configurationPayloadId: 1,
  cursor: { occurrenceId: 's1', ruleId: 'r1' },
  history: [],
};

const payload: WorkflowPayload = {
  formatVersion: 3,
  sections: [
    {
      occurrenceId: 's1',
      displayName: 'Safety Inspection',
      rules: [
        {
          ruleId: 'r1',
          type: 'SAFETY_GATE',
          displayName: 'Is battery damaged?',
          instructions: 'Inspect battery casing for swelling.',
          hazardousAnswer: 'YES',
        },
      ],
    },
  ],
};

describe('RuleExecutionCard', () => {
  it('renders section, rule name, instructions and radio options for Safety Gate', () => {
    const onAnswerChange = vi.fn();
    const onSubmit = vi.fn();

    render(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={payload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload }}
          identity="test"
          currentRule={{ section: payload.sections[0], rule: payload.sections[0].rules[0] }}
          supported={true}
          busy={false}
          blocked={false}
          answer=""
          onAnswerChange={onAnswerChange}
          defectPhotos={[]}
          onDefectPhotosChange={vi.fn()}
          finalPhotos={[]}
          onFinalPhotosChange={vi.fn()}
          previewKey=""
          activePreview={null}
          onRetryPayload={vi.fn()}
          onRetryPreview={vi.fn()}
          onSubmit={onSubmit}
        />
      </MantineProvider>
    );

    expect(screen.getAllByText('Safety Inspection').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Is battery damaged?').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Inspect battery casing for swelling.').length).toBeGreaterThan(0);

    const yesRadio = screen.getByLabelText('Yes');
    const noRadio = screen.getByLabelText('No');
    expect(yesRadio).toBeInTheDocument();
    expect(noRadio).toBeInTheDocument();

    const submitBtn = screen.getByText('Submit');
    expect(submitBtn).toBeDisabled();

    fireEvent.click(yesRadio);
    expect(onAnswerChange).toHaveBeenCalledWith('YES');
  });

  it('enables submit button when answer is provided', () => {
    const onSubmit = vi.fn();

    render(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={payload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload }}
          identity="test"
          currentRule={{ section: payload.sections[0], rule: payload.sections[0].rules[0] }}
          supported={true}
          busy={false}
          blocked={false}
          answer="NO"
          onAnswerChange={vi.fn()}
          defectPhotos={[]}
          onDefectPhotosChange={vi.fn()}
          finalPhotos={[]}
          onFinalPhotosChange={vi.fn()}
          previewKey=""
          activePreview={null}
          onRetryPayload={vi.fn()}
          onRetryPreview={vi.fn()}
          onSubmit={onSubmit}
        />
      </MantineProvider>
    );

    const submitBtn = screen.getByText('Submit');
    expect(submitBtn).toBeEnabled();
    fireEvent.click(submitBtn);
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });
});
