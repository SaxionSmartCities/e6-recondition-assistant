import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import QuickActionGrid from './QuickActionGrid';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('QuickActionGrid', () => {
  it('renders operator-specific actions and handles intake click', () => {
    const handleIntake = vi.fn();
    const handleResume = vi.fn();
    const handleTech = vi.fn();
    const handleEscalations = vi.fn();

    renderWithTheme(
      <QuickActionGrid
        perspective="OPERATOR"
        onOpenIntake={handleIntake}
        onResumeActiveJob={handleResume}
        onOpenTechQueue={handleTech}
        onOpenEscalations={handleEscalations}
        activeJobCount={3}
      />,
    );

    const scanButtons = screen.getAllByRole('button', { name: /Scan \/ Intake Device/i });
    expect(scanButtons.length).toBeGreaterThan(0);

    fireEvent.click(scanButtons[0]);
    expect(handleIntake).toHaveBeenCalledTimes(1);

    const resumeButton = screen.getByRole('button', { name: /Resume In-Progress/i });
    expect(resumeButton).toBeInTheDocument();
    fireEvent.click(resumeButton);
    expect(handleResume).toHaveBeenCalledTimes(1);
  });

  it('renders technician-specific primary cards', () => {
    const handleTech = vi.fn();

    renderWithTheme(
      <QuickActionGrid
        perspective="TECHNICIAN"
        onOpenIntake={vi.fn()}
        onResumeActiveJob={vi.fn()}
        onOpenTechQueue={handleTech}
        onOpenEscalations={vi.fn()}
      />,
    );

    const techButton = screen.getByRole('button', { name: /Diagnose/i });
    expect(techButton).toBeInTheDocument();
    fireEvent.click(techButton);
    expect(handleTech).toHaveBeenCalledTimes(1);
  });

  it('renders technical diagnostics card with displayed badge count when provided', () => {
    renderWithTheme(
      <QuickActionGrid
        perspective="TECHNICIAN"
        onOpenIntake={vi.fn()}
        onResumeActiveJob={vi.fn()}
        onOpenTechQueue={vi.fn()}
        onOpenEscalations={vi.fn()}
        techReviewCount={5}
      />,
    );

    expect(screen.getByText('5 shown')).toBeInTheDocument();
  });

  it('renders supervisor-specific escalation cards with displayed count', () => {
    const handleEscalations = vi.fn();

    renderWithTheme(
      <QuickActionGrid
        perspective="SUPERVISOR"
        onOpenIntake={vi.fn()}
        onResumeActiveJob={vi.fn()}
        onOpenTechQueue={vi.fn()}
        onOpenEscalations={handleEscalations}
        escalationCount={4}
      />,
    );

    expect(screen.getByText('4 shown')).toBeInTheDocument();
    const reviewButton = screen.getByRole('button', { name: /Review & Resolve/i });
    expect(reviewButton).toBeInTheDocument();
    fireEvent.click(reviewButton);
    expect(handleEscalations).toHaveBeenCalledTimes(1);
  });
});
