import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import type { ConfigurationRuleRead, ConfigurationSectionRuleRead } from '@api/model';
import {
  fromConfigurationRule,
  fromConfigurationSectionRule,
  fromResolvedWorkflowRule,
  phaseColor,
  RuleCard,
  ruleTypeColor,
} from './RuleCard';

describe('RuleCard and helpers', () => {
  describe('color helpers', () => {
    it('returns expected colors for workflow phases', () => {
      expect(phaseColor('SAFETY_CHECK')).toBe('orange');
      expect(phaseColor('INSPECTION')).toBe('blue');
      expect(phaseColor('ACTION')).toBe('teal');
      expect(phaseColor('UNKNOWN')).toBe('gray');
      expect(phaseColor(null)).toBe('gray');
      expect(phaseColor(undefined)).toBe('gray');
    });

    it('returns expected colors for rule types', () => {
      expect(ruleTypeColor('SAFETY_GATE')).toBe('red');
      expect(ruleTypeColor('INSPECTION_POINT')).toBe('blue');
      expect(ruleTypeColor('APPROVED_ACTION')).toBe('teal');
      expect(ruleTypeColor('OTHER')).toBe('gray');
      expect(ruleTypeColor(null)).toBe('gray');
      expect(ruleTypeColor(undefined)).toBe('gray');
    });
  });

  describe('adapter functions', () => {
    it('converts ResolvedWorkflowRuleLike to DisplayRule', () => {
      const display = fromResolvedWorkflowRule({
        ruleId: 'r1',
        displayName: 'Check cable',
        type: 'SAFETY_GATE',
        weight: 3,
        instructions: 'Look for cuts',
        hazardousAnswer: 'YES',
        safetyPriority: 'URGENT',
        scrapOnFailure: true,
        handlingInstructions: 'Tag and isolate',
      });

      expect(display).toEqual({
        id: 'r1',
        ruleKey: 'r1',
        ruleId: 'r1',
        displayName: 'Check cable',
        ruleType: 'SAFETY_GATE',
        weight: 3,
        instructions: 'Look for cuts',
        hazardousAnswer: 'YES',
        safetyPriority: 'URGENT',
        scrapOnFailure: true,
        handlingInstructions: 'Tag and isolate',
      });
    });

    it('converts ConfigurationSectionRuleRead to DisplayRule', () => {
      const sectionRule: ConfigurationSectionRuleRead = {
        sortOrder: 1,
        scoreWeight: 2.5,
        rule: {
          id: 42,
          ruleKey: 'cable_check',
          displayName: 'Cable inspection',
          ruleType: 'INSPECTION_POINT',
          prompt: 'Inspect cord',
          hazardousAnswer: 'NO',
          safetyPriority: 'NORMAL',
          scrapOnFailure: false,
          handlingInstructions: 'Wear gloves',
          photoRequired: true,
          fixable: true,
          correctiveAction: 'Replace cord',
          recordVersion: 1,
        },
      };

      const display = fromConfigurationSectionRule(sectionRule);
      expect(display).toEqual({
        id: 42,
        ruleKey: 'cable_check',
        ruleId: 'cable_check',
        displayName: 'Cable inspection',
        ruleType: 'INSPECTION_POINT',
        weight: 2.5,
        instructions: 'Inspect cord',
        prompt: 'Inspect cord',
        hazardousAnswer: 'NO',
        safetyPriority: 'NORMAL',
        scrapOnFailure: false,
        handlingInstructions: 'Wear gloves',
        photoRequired: true,
        fixable: true,
        correctiveAction: 'Replace cord',
      });
    });

    it('converts ConfigurationRuleRead with device family and risk characteristic to DisplayRule', () => {
      const rule: ConfigurationRuleRead = {
        id: 8,
        recordVersion: 3,
        ruleKey: 'safety',
        displayName: 'Safety check',
        ruleType: 'SAFETY_GATE',
        organizationId: 5,
        deviceFamilyId: 7,
        prompt: 'Check first',
        riskCharacteristicId: 101,
        scrapOnFailure: true,
        handlingInstructions: 'Quarantine immediately.',
        hazardousAnswer: 'YES',
        safetyPriority: 'URGENT',
        retired: true,
      };

      const display = fromConfigurationRule(
        rule,
        [{ id: 101, code: 'ELEC_01', characteristic: 'Electrical Shock Hazard' }],
        [{ id: 7, displayName: 'Appliances' }],
      );

      expect(display).toEqual({
        id: 8,
        ruleKey: 'safety',
        ruleId: 'safety',
        displayName: 'Safety check',
        ruleType: 'SAFETY_GATE',
        prompt: 'Check first',
        instructions: 'Check first',
        hazardousAnswer: 'YES',
        safetyPriority: 'URGENT',
        scrapOnFailure: true,
        photoRequired: undefined,
        fixable: undefined,
        correctiveAction: undefined,
        handlingInstructions: 'Quarantine immediately.',
        deviceFamily: 'Appliances',
        deviceFamilyId: 7,
        riskCharacteristic: 'Electrical Shock Hazard',
        retired: true,
        recordVersion: 3,
      });
    });
  });

  describe('RuleCard rendering', () => {
    it('renders basic rule with default subtitle key', () => {
      render(
        <MantineProvider>
          <RuleCard
            rule={{
              displayName: 'Check Battery',
              ruleKey: 'batt_check',
              ruleType: 'INSPECTION_POINT',
            }}
          />
        </MantineProvider>,
      );

      expect(screen.getByText('Check Battery')).toBeInTheDocument();
      expect(screen.getByText('batt_check')).toBeInTheDocument();
      expect(screen.getByText(/INSPECTION_POINT/)).toBeInTheDocument();
    });

    it('renders inline key when inlineKey is true', () => {
      render(
        <MantineProvider>
          <RuleCard
            inlineKey
            rule={{
              displayName: 'Check Battery',
              ruleKey: 'batt_check',
              ruleType: 'INSPECTION_POINT',
            }}
          />
        </MantineProvider>,
      );

      expect(screen.getByText('Check Battery (batt_check)')).toBeInTheDocument();
    });

    it('renders badges, instructions, and handling instructions', () => {
      render(
        <MantineProvider>
          <RuleCard
            rule={{
              displayName: 'Emergency Stop Test',
              ruleKey: 'estop',
              ruleType: 'SAFETY_GATE',
              weight: 5,
              hazardousAnswer: 'FAIL',
              safetyPriority: 'URGENT',
              scrapOnFailure: true,
              photoRequired: true,
              fixable: true,
              correctiveAction: 'Replace switch',
              instructions: 'Press the red button',
              handlingInstructions: 'Do not connect mains power',
            }}
          />
        </MantineProvider>,
      );

      expect(screen.getByText(/Weight: 5/)).toBeInTheDocument();
      expect(screen.getByText('Hazardous answer: FAIL')).toBeInTheDocument();
      expect(screen.getByText('Safety priority: URGENT')).toBeInTheDocument();
      expect(screen.getByText('Scrap on failure')).toBeInTheDocument();
      expect(screen.getByText(/Photo required/)).toBeInTheDocument();
      expect(screen.getByText(/Fixable: Yes \(Replace switch\)/)).toBeInTheDocument();
      expect(screen.getByText('Press the red button')).toBeInTheDocument();
      expect(screen.getByText('Do not connect mains power')).toBeInTheDocument();
    });

    it('renders catalog metadata, badges, and actions slot', () => {
      render(
        <MantineProvider>
          <RuleCard
            rule={{
              id: 99,
              displayName: 'Ground wire test',
              ruleKey: 'ground_wire',
              ruleType: 'SAFETY_GATE',
              deviceFamily: 'Electronics',
              deviceFamilyId: 4,
              riskCharacteristic: 'Short Circuit Risk',
              recordVersion: 5,
              retired: true,
            }}
            actions={<button type="button">Delete</button>}
          />
        </MantineProvider>,
      );

      expect(screen.getByText('Ground wire test')).toBeInTheDocument();
      expect(screen.getByText('ID: 99')).toBeInTheDocument();
      expect(screen.getByText('Retired')).toBeInTheDocument();
      expect(screen.getByText('Electronics')).toBeInTheDocument();
      expect(screen.getByText('Short Circuit Risk')).toBeInTheDocument();
      expect(screen.getByText(/version: 5/i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Delete' })).toBeInTheDocument();
    });

    it('gracefully omits optional elements when not provided', () => {
      render(
        <MantineProvider>
          <RuleCard
            rule={{
              displayName: 'Simple Rule',
              ruleType: 'APPROVED_ACTION',
            }}
          />
        </MantineProvider>,
      );

      expect(screen.getByText('Simple Rule')).toBeInTheDocument();
      expect(screen.queryByText(/Weight/)).not.toBeInTheDocument();
      expect(screen.queryByText(/Hazardous/)).not.toBeInTheDocument();
      expect(screen.queryByText(/Safety priority/)).not.toBeInTheDocument();
      expect(screen.queryByText(/Scrap on failure/)).not.toBeInTheDocument();
      expect(screen.queryByText(/Photo required/)).not.toBeInTheDocument();
      expect(screen.queryByText(/Fixable/)).not.toBeInTheDocument();
    });
  });
});
