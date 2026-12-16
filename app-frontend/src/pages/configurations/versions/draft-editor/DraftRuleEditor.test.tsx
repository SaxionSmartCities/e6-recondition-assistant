import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { DraftRuleEditor, type DraftRuleFormData } from './DraftRuleEditor';
import type { ConfigurationRuleRead } from '@api/model';

const mockRiskCharacteristics = [
  { id: 101, code: 'ELEC_01', characteristic: 'Electrical Shock Hazard' },
];

describe('DraftRuleEditor', () => {
  it('initializes local state for new rule and updates fields locally on input', () => {
    const setDirty = vi.fn();
    const onSave = vi.fn();
    const onRuleTypeChange = vi.fn();

    render(
      <MantineProvider>
        <DraftRuleEditor
          rule="new"
          createdRuleId={null}
          conflicted={false}
          saving={false}
          riskCharacteristics={mockRiskCharacteristics}
          defaultRuleType="SAFETY_GATE"
          defaultFamilyId={42}
          onRuleTypeChange={onRuleTypeChange}
          setDirty={setDirty}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    const ruleKeyInput = screen.getByLabelText('Rule key');
    const ruleNameInput = screen.getByLabelText('Rule name');
    const familyCheckbox = screen.getByLabelText('Limit to device family');

    expect(ruleKeyInput).toHaveValue('');
    expect(ruleNameInput).toHaveValue('');
    expect(familyCheckbox).toBeChecked();

    fireEvent.change(ruleKeyInput, { target: { value: 'my_rule' } });
    expect(ruleKeyInput).toHaveValue('my_rule');
    expect(setDirty).toHaveBeenCalledWith(true);

    fireEvent.change(ruleNameInput, { target: { value: 'My Rule Display' } });
    expect(ruleNameInput).toHaveValue('My Rule Display');

    fireEvent.click(familyCheckbox);
    expect(familyCheckbox).not.toBeChecked();
    expect(setDirty).toHaveBeenCalledWith(true);
  });

  it('initializes local state from existing rule and submits form data on save', () => {
    const setDirty = vi.fn();
    const onSave = vi.fn();

    const existingRule: ConfigurationRuleRead = {
      id: 12,
      recordVersion: 1,
      ruleKey: 'existing_check',
      displayName: 'Existing Check Rule',
      ruleType: 'SAFETY_GATE',
      prompt: 'Is it safe?',
      deviceFamilyId: 5,
      handlingInstructions: 'Be careful',
      hazardousAnswer: 'YES',
      safetyPriority: 'URGENT',
      riskCharacteristicId: 101,
      scrapOnFailure: true,
    };

    render(
      <MantineProvider>
        <DraftRuleEditor
          rule={existingRule}
          createdRuleId={null}
          conflicted={false}
          saving={false}
          riskCharacteristics={mockRiskCharacteristics}
          setDirty={setDirty}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    expect(screen.getByLabelText('Rule key')).toHaveValue('existing_check');
    expect(screen.getByLabelText('Rule key')).toBeDisabled();
    expect(screen.getByLabelText('Rule name')).toHaveValue('Existing Check Rule');
    expect(screen.getByLabelText('Prompt')).toHaveValue('Is it safe?');
    expect(screen.getByLabelText('Physical handling instructions')).toHaveValue('Be careful');
    expect(screen.getByLabelText('Scrap directly on failure')).toBeChecked();
    expect(screen.getByLabelText('Limit to device family')).toBeChecked();

    fireEvent.change(screen.getByLabelText('Rule name'), {
      target: { value: 'Updated Check Rule' },
    });
    expect(screen.getByLabelText('Rule name')).toHaveValue('Updated Check Rule');

    const saveButton = screen.getByRole('button', { name: 'Save rule' });
    expect(saveButton).toBeEnabled();
    fireEvent.click(saveButton);

    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining<Partial<DraftRuleFormData>>({
        ruleKey: 'existing_check',
        ruleName: 'Updated Check Rule',
        ruleType: 'SAFETY_GATE',
        prompt: 'Is it safe?',
        family: '5',
        handlingInstructions: 'Be careful',
        hazardousAnswer: 'YES',
        safetyPriority: 'URGENT',
        riskCharacteristicId: '101',
        scrapOnFailure: true,
      }),
    );
  });

  it('submits empty family string when checkbox is unchecked on a new rule', () => {
    const onSave = vi.fn();

    render(
      <MantineProvider>
        <DraftRuleEditor
          rule="new"
          createdRuleId={null}
          conflicted={false}
          saving={false}
          riskCharacteristics={mockRiskCharacteristics}
          defaultRuleType="APPROVED_ACTION"
          defaultFamilyId={42}
          setDirty={vi.fn()}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'rule_no_fam' } });
    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'No Family Rule' } });

    const familyCheckbox = screen.getByLabelText('Limit to device family');
    expect(familyCheckbox).toBeChecked();
    fireEvent.click(familyCheckbox);
    expect(familyCheckbox).not.toBeChecked();

    const saveButton = screen.getByRole('button', { name: 'Save rule' });
    expect(saveButton).toBeEnabled();
    fireEvent.click(saveButton);

    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining<Partial<DraftRuleFormData>>({
        ruleKey: 'rule_no_fam',
        ruleName: 'No Family Rule',
        family: '',
      }),
    );
  });

  it('initializes checkbox as unchecked for existing rule without family ID', () => {
    const onSave = vi.fn();

    const existingRule: ConfigurationRuleRead = {
      id: 20,
      recordVersion: 1,
      ruleKey: 'global_check',
      displayName: 'Global Check Rule',
      ruleType: 'APPROVED_ACTION',
      prompt: 'Check all',
      deviceFamilyId: undefined,
      scrapOnFailure: false,
    };

    render(
      <MantineProvider>
        <DraftRuleEditor
          rule={existingRule}
          createdRuleId={null}
          conflicted={false}
          saving={false}
          riskCharacteristics={mockRiskCharacteristics}
          setDirty={vi.fn()}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    const familyCheckbox = screen.getByLabelText('Limit to device family');
    expect(familyCheckbox).not.toBeChecked();

    const saveButton = screen.getByRole('button', { name: 'Save rule' });
    expect(saveButton).toBeEnabled();
    fireEvent.click(saveButton);

    expect(onSave).toHaveBeenCalledWith(
      expect.objectContaining<Partial<DraftRuleFormData>>({
        ruleKey: 'global_check',
        ruleName: 'Global Check Rule',
        family: '',
      }),
    );
  });

  it('disables save button when required fields are missing', () => {
    const onSave = vi.fn();

    render(
      <MantineProvider>
        <DraftRuleEditor
          rule="new"
          createdRuleId={null}
          conflicted={false}
          saving={false}
          riskCharacteristics={mockRiskCharacteristics}
          defaultRuleType="SAFETY_GATE"
          setDirty={vi.fn()}
          onSave={onSave}
        />
      </MantineProvider>,
    );

    const saveButton = screen.getByRole('button', { name: 'Save rule' });
    expect(saveButton).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Rule key'), { target: { value: 'rule_1' } });
    expect(saveButton).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Rule name'), { target: { value: 'Rule Name' } });
    // Still disabled because SAFETY_GATE requires hazardousAnswer
    expect(saveButton).toBeDisabled();
  });
});
