import { render, screen, fireEvent } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MantineProvider } from '@mantine/core';
import type { ConfigurationRuleRead } from '@api/model';
import { LinkCatalogRuleModal } from './LinkCatalogRuleModal';

const sampleRules: ConfigurationRuleRead[] = [
  {
    id: 1,
    ruleKey: 'sg_battery',
    displayName: 'Battery Check',
    ruleType: 'SAFETY_GATE',
    prompt: 'Is the battery swollen?',
    hazardousAnswer: 'YES',
    safetyPriority: 'URGENT',
    scrapOnFailure: true,
    recordVersion: 1,
  },
  {
    id: 2,
    ruleKey: 'ip_casing',
    displayName: 'Casing Scratches',
    ruleType: 'INSPECTION_POINT',
    prompt: 'Inspect top housing for damage',
    photoRequired: true,
    fixable: true,
    correctiveAction: 'Buff out or replace casing',
    recordVersion: 1,
  },
  {
    id: 3,
    ruleKey: 'aa_clean',
    displayName: 'Clean Contacts',
    ruleType: 'APPROVED_ACTION',
    prompt: 'Clean electrical contacts with alcohol wipe',
    recordVersion: 1,
  },
  {
    id: 4,
    ruleKey: 'sg_vacuum_specific',
    displayName: 'Vacuum Filter Gate',
    ruleType: 'SAFETY_GATE',
    prompt: 'Is HEPA filter missing?',
    hazardousAnswer: 'YES',
    deviceFamilyId: 99, // specific family
    recordVersion: 1,
  },
];

describe('LinkCatalogRuleModal', () => {
  it('renders matching catalog rules and handles linking', () => {
    const onLinkRule = vi.fn();
    const onClose = vi.fn();

    render(
      <MantineProvider>
        <LinkCatalogRuleModal
          opened={true}
          onClose={onClose}
          sectionTitle="1. safety"
          catalogRules={sampleRules}
          alreadyLinkedRuleIds={[1]}
          onLinkRule={onLinkRule}
        />
      </MantineProvider>,
    );

    expect(screen.getByText('Link Rule from Catalog')).toBeInTheDocument();
    expect(screen.getByText('1. safety')).toBeInTheDocument();

    // Rule 1 is already linked
    expect(screen.getByText('Battery Check')).toBeInTheDocument();
    expect(screen.getByText('Already linked')).toBeInTheDocument();

    // Rule 2 is not linked, should have a link button
    expect(screen.getByText('Casing Scratches')).toBeInTheDocument();
    const linkButtons = screen.getAllByRole('button', { name: 'Link rule' });
    expect(linkButtons.length).toBeGreaterThan(0);

    // Link Rule 2
    fireEvent.click(linkButtons[0]);
    expect(onLinkRule).toHaveBeenCalledWith(2);

    // Close button
    fireEvent.click(screen.getByRole('button', { name: 'Close' }));
    expect(onClose).toHaveBeenCalled();
  });

  it('filters rules by text search query', () => {
    render(
      <MantineProvider>
        <LinkCatalogRuleModal
          opened={true}
          onClose={vi.fn()}
          catalogRules={sampleRules}
          alreadyLinkedRuleIds={[]}
          onLinkRule={vi.fn()}
        />
      </MantineProvider>,
    );

    const searchInput = screen.getByPlaceholderText('Search rules by name, key, or prompt...');
    fireEvent.change(searchInput, { target: { value: 'swollen' } });

    expect(screen.getByText('Battery Check')).toBeInTheDocument();
    expect(screen.queryByText('Casing Scratches')).not.toBeInTheDocument();
    expect(screen.queryByText('Clean Contacts')).not.toBeInTheDocument();
  });

  it('filters out incompatible rules when compatibleOnly is checked', () => {
    render(
      <MantineProvider>
        <LinkCatalogRuleModal
          opened={true}
          onClose={vi.fn()}
          catalogRules={sampleRules}
          alreadyLinkedRuleIds={[]}
          effectiveFamilyId={5} // Does not match Rule 4 (which has family 99)
          onLinkRule={vi.fn()}
        />
      </MantineProvider>,
    );

    // Rule 4 requires family 99, effectiveFamilyId is 5, so it should be filtered out
    expect(screen.queryByText('Vacuum Filter Gate')).not.toBeInTheDocument();

    // Uncheck compatible only
    const compatCheckbox = screen.getByLabelText('Show compatible rules only');
    fireEvent.click(compatCheckbox);

    // Now Rule 4 should be visible
    expect(screen.getByText('Vacuum Filter Gate')).toBeInTheDocument();
  });
});
