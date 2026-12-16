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
          displayName: 'Battery Damage',
          instructions: 'Is the battery swollen, leaking, or cracked?',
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
    expect(screen.getAllByText('Battery Damage').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Is the battery swollen, leaking, or cracked?').length).toBeGreaterThan(0);

    const yesRadio = screen.getByLabelText('Yes');
    const noRadio = screen.getByLabelText('No');
    expect(yesRadio).toBeInTheDocument();
    expect(noRadio).toBeInTheDocument();

    const submitBtn = screen.getByRole('button', { name: 'Submit' });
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

    const submitBtn = screen.getByRole('button', { name: 'Submit' });
    expect(submitBtn).toBeEnabled();
    fireEvent.click(submitBtn);
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });

  it('triggers 1-tap immediate submission when clicking the safe / pass action card', () => {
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

    // Hazardous answer is YES, so NO is the safe / pass answer
    const passButton = screen.getByRole('button', { name: /No.*Advances to next rule/i });
    expect(passButton).toBeInTheDocument();

    fireEvent.click(passButton);
    expect(onAnswerChange).toHaveBeenCalledWith('NO');
    expect(onSubmit).toHaveBeenCalledWith('NO');
  });

  it('expands exception panel without auto-advancing when clicking defect / hazard action card', () => {
    const onAnswerChange = vi.fn();
    const onSubmit = vi.fn();

    const inspectionPayload: WorkflowPayload = {
      formatVersion: 3,
      sections: [
        {
          occurrenceId: 's1',
          displayName: 'Visual Inspection',
          rules: [
            {
              ruleId: 'r1',
              type: 'INSPECTION_POINT',
              displayName: 'Check screen condition',
            },
          ],
        },
      ],
    };

    const { rerender } = render(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={inspectionPayload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload: inspectionPayload }}
          identity="test"
          currentRule={{ section: inspectionPayload.sections[0], rule: inspectionPayload.sections[0].rules[0] }}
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

    const failButton = screen.getByRole('button', { name: /Defect found.*Requires defect photo/i });
    expect(failButton).toBeInTheDocument();

    fireEvent.click(failButton);
    expect(onAnswerChange).toHaveBeenCalledWith('FAIL');
    expect(onSubmit).not.toHaveBeenCalled();

    // Rerender with answer="FAIL" to check expanded panel
    rerender(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={inspectionPayload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload: inspectionPayload }}
          identity="test"
          currentRule={{ section: inspectionPayload.sections[0], rule: inspectionPayload.sections[0].rules[0] }}
          supported={true}
          busy={false}
          blocked={false}
          answer="FAIL"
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

    expect(screen.getByText(/Defect identified — stage required evidence before proceeding/i)).toBeInTheDocument();
    expect(screen.getByLabelText('Choose or capture photos')).toBeInTheDocument();
  });

  it('prompts for final photo instead of auto-submitting when preview marks final disposition', () => {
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
          previewKey="test-preview-key"
          activePreview={{ key: 'test-preview-key', status: 'ready', final: true }}
          onRetryPayload={vi.fn()}
          onRetryPreview={vi.fn()}
          onSubmit={onSubmit}
        />
      </MantineProvider>
    );

    const passButton = screen.getByRole('button', { name: /No.*Requires final photo/i });
    fireEvent.click(passButton);
    expect(onAnswerChange).toHaveBeenCalledWith('NO');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('expands exception panel and renders optional photo capture when recording a failed action', () => {
    const onAnswerChange = vi.fn();
    const onSubmit = vi.fn();

    const actionPayload: WorkflowPayload = {
      formatVersion: 3,
      sections: [
        {
          occurrenceId: 's1',
          displayName: 'Action Section',
          rules: [
            {
              ruleId: 'r1',
              type: 'APPROVED_ACTION',
              displayName: 'Clean battery contacts',
            },
          ],
        },
      ],
    };

    const { rerender } = render(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={actionPayload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload: actionPayload }}
          identity="test"
          currentRule={{ section: actionPayload.sections[0], rule: actionPayload.sections[0].rules[0] }}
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

    const failButton = screen.getByRole('button', { name: /Issue not corrected.*Record exception/i });
    expect(failButton).toBeInTheDocument();

    fireEvent.click(failButton);
    expect(onAnswerChange).toHaveBeenCalledWith('FAIL');
    expect(onSubmit).not.toHaveBeenCalled();

    rerender(
      <MantineProvider theme={theme}>
        <RuleExecutionCard
          state={state}
          payload={actionPayload}
          payloadId={1}
          payloadResult={{ identity: 'test', id: 1, payload: actionPayload }}
          identity="test"
          currentRule={{ section: actionPayload.sections[0], rule: actionPayload.sections[0].rules[0] }}
          supported={true}
          busy={false}
          blocked={false}
          answer="FAIL"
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

    expect(screen.getByText(/Issue not corrected — you may optionally attach photos before proceeding/i)).toBeInTheDocument();
    expect(screen.getByLabelText('Choose or capture photos')).toBeInTheDocument();

    const submitBtn = screen.getByRole('button', { name: 'Submit' });
    expect(submitBtn).toBeEnabled();
    fireEvent.click(submitBtn);
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });
});
