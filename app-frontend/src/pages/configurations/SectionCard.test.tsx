import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { SectionCard } from './SectionCard';

describe('SectionCard', () => {
  it('renders section title, badges, cutoffs, and children when expanded', () => {
    const onToggle = vi.fn();
    render(
      <MantineProvider>
        <SectionCard
          displayName="Safety Inspection"
          phase="SAFETY_CHECK"
          occurrenceId="sec:safety:1"
          rulesCount={3}
          scrapCutoff={0}
          escalationCutoff={5}
          scrapOnAllScoredRulesFail={false}
          isCollapsed={false}
          onToggleCollapse={onToggle}
        >
          <div>Child rule content</div>
        </SectionCard>
      </MantineProvider>,
    );

    expect(screen.getByRole('heading', { name: 'Safety Inspection' })).toBeInTheDocument();
    expect(screen.getByText('Phase: SAFETY_CHECK')).toBeInTheDocument();
    expect(screen.getByText('sec:safety:1')).toBeInTheDocument();
    expect(screen.getByText('3 Rules')).toBeInTheDocument();
    expect(screen.getByText('Scrap cutoff: 0')).toBeInTheDocument();
    expect(screen.getByText('Escalation cutoff: 5')).toBeInTheDocument();
    expect(screen.getByText('Scrap on all scored rules fail: false')).toBeInTheDocument();
    expect(screen.getByText('Child rule content')).toBeInTheDocument();

    const collapseBtn = screen.getByRole('button', { name: 'Collapse' });
    expect(collapseBtn).toBeInTheDocument();
    fireEvent.click(collapseBtn);
    expect(onToggle).toHaveBeenCalledOnce();
  });

  it('hides children and displays Expand button when collapsed', () => {
    const onToggle = vi.fn();
    render(
      <MantineProvider>
        <SectionCard
          displayName="Cleaning"
          rulesCount={0}
          isCollapsed={true}
          onToggleCollapse={onToggle}
        >
          <div>Hidden child</div>
        </SectionCard>
      </MantineProvider>,
    );

    expect(screen.getByRole('heading', { name: 'Cleaning' })).toBeInTheDocument();
    expect(screen.queryByText('Hidden child')).not.toBeInTheDocument();

    const expandBtn = screen.getByRole('button', { name: 'Expand' });
    expect(expandBtn).toBeInTheDocument();
    fireEvent.click(expandBtn);
    expect(onToggle).toHaveBeenCalledOnce();
  });

  it('omits optional elements when not provided', () => {
    render(
      <MantineProvider>
        <SectionCard displayName="Minimal Section" rulesCount={1}>
          <div>Rule 1</div>
        </SectionCard>
      </MantineProvider>,
    );

    expect(screen.getByRole('heading', { name: 'Minimal Section' })).toBeInTheDocument();
    expect(screen.queryByText(/Phase:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Scrap cutoff:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Escalation cutoff:/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Scrap on all scored rules fail:/)).not.toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(screen.getByText('Rule 1')).toBeInTheDocument();
  });

  it('renders authoring badges and formatted cutoffs when provided', () => {
    render(
      <MantineProvider>
        <SectionCard
          displayName="Authoring Section"
          sortOrder={1}
          required={true}
          overrideMode="REPLACE"
          rulesCount={2}
          scoreLowerCutoff={2.5}
          scoreUpperCutoff={7.0}
          scrapOnAllScoredRulesFail={true}
          booleanCutoffFormat="yesNo"
        >
          <div>Rules here</div>
        </SectionCard>
      </MantineProvider>,
    );

    expect(screen.getByRole('heading', { name: 'Authoring Section' })).toBeInTheDocument();
    expect(screen.getByText('Order: 1')).toBeInTheDocument();
    expect(screen.getByText('Override mode: REPLACE')).toBeInTheDocument();
    expect(screen.getByText('Required: Yes')).toBeInTheDocument();
    expect(screen.getByText('2 Rules')).toBeInTheDocument();
    expect(screen.getByText('Score cutoffs: 2.5 – 7')).toBeInTheDocument();
    expect(screen.getByText('Scrap on all scored rules fail: Yes')).toBeInTheDocument();
    expect(screen.getByText('Rules here')).toBeInTheDocument();
  });
});
