import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { DraftSectionEditor, type DraftSectionFormData } from './DraftSectionEditor';
import type { ConfigurationVersionRead } from '@api/model';

const mockSection: ConfigurationVersionRead['sections'][number] = {
  id: 3,
  recordVersion: 1,
  sectionDefinitionKey: 'safety',
  sortOrder: 1,
  required: true,
  overrideMode: 'REPLACE',
  scoreLowerCutoff: 2.0,
  scoreUpperCutoff: 8.0,
  scrapOnAllScoredRulesFail: false,
  rules: [
    {
      sortOrder: 1,
      rule: {
        id: 10,
        recordVersion: 1,
        ruleKey: 'rule_a',
        displayName: 'Rule A',
        ruleType: 'SAFETY_GATE',
      },
      scoreWeight: 1.5,
    },
    {
      sortOrder: 2,
      rule: {
        id: 11,
        recordVersion: 1,
        ruleKey: 'rule_b',
        displayName: 'Rule B',
        ruleType: 'SAFETY_GATE',
      },
      scoreWeight: 2.0,
    },
  ],
};

describe('DraftSectionEditor', () => {
  it('initializes local state from section and updates fields locally on input', () => {
    const setDirty = vi.fn();
    const onSave = vi.fn();

    render(
      <MantineProvider>
        <DraftSectionEditor
          section={mockSection}
          isFamilySet={false}
          catalogRules={[]}
          catalogError={null}
          reloadCatalog={vi.fn()}
          deviceOrFamilyError={null}
          reloadDeviceOrFamily={vi.fn()}
          effectiveFamilyId={undefined}
          scopeType="GLOBAL"
          organizationId={undefined}
          sectionPhaseType="SAFETY_CHECK"
          conflicted={false}
          saving={false}
          setDirty={setDirty}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    const orderInput = screen.getByLabelText('Order');
    expect(orderInput).toHaveValue(1);

    const lowerInput = screen.getByLabelText('Score lower cutoff');
    expect(lowerInput).toHaveValue(2);

    const upperInput = screen.getByLabelText('Score upper cutoff');
    expect(upperInput).toHaveValue(8);

    const weightInputs = screen.getAllByPlaceholderText('Score weight');
    expect(weightInputs).toHaveLength(2);
    expect(weightInputs[0]).toHaveValue(1.5);
    expect(weightInputs[1]).toHaveValue(2);

    // Save button initially disabled because form is not dirty
    const saveButton = screen.getByRole('button', { name: 'Save' });
    expect(saveButton).toBeDisabled();

    // Type into order
    fireEvent.change(orderInput, { target: { value: '4' } });
    expect(orderInput).toHaveValue(4);
    expect(setDirty).toHaveBeenCalledWith(true);
    expect(saveButton).toBeEnabled();

    // Type into score weight
    fireEvent.change(weightInputs[0], { target: { value: '3.5' } });
    expect(weightInputs[0]).toHaveValue(3.5);

    fireEvent.click(saveButton);
    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining<Partial<DraftSectionFormData>>({
        order: '4',
        required: true,
        mode: 'REPLACE',
        lowerCutoff: '2',
        upperCutoff: '8',
        ruleIds: [10, 11],
        ruleWeights: { 10: '3.5', 11: '2' },
      }),
    );
  });

  it('reorders rules locally', () => {
    const onSave = vi.fn();

    render(
      <MantineProvider>
        <DraftSectionEditor
          section={mockSection}
          isFamilySet={false}
          catalogRules={[]}
          catalogError={null}
          reloadCatalog={vi.fn()}
          deviceOrFamilyError={null}
          reloadDeviceOrFamily={vi.fn()}
          effectiveFamilyId={undefined}
          scopeType="GLOBAL"
          organizationId={undefined}
          sectionPhaseType="SAFETY_CHECK"
          conflicted={false}
          saving={false}
          setDirty={vi.fn()}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    const downButtons = screen.getAllByRole('button', { name: 'Move down' });
    // Move first rule down
    fireEvent.click(downButtons[0]);

    const saveButton = screen.getByRole('button', { name: 'Save' });
    expect(saveButton).toBeEnabled();
    fireEvent.click(saveButton);

    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining<Partial<DraftSectionFormData>>({
        ruleIds: [11, 10],
      }),
    );
  });
});
