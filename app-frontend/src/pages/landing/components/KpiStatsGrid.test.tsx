import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import KpiStatsGrid from './KpiStatsGrid';
import type { ShopKpiStats } from '../../../models/landing';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('KpiStatsGrid', () => {
  const mockStats: ShopKpiStats = {
    activeJobsCount: 15,
    completedTodayCount: 42,
    escalationsPendingCount: 2,
    firstPassYieldPercentage: 96.5,
    averageCycleTimeMinutes: 14.2,
  };

  it('renders all 4 operational metric cards with correct values', () => {
    renderWithTheme(<KpiStatsGrid stats={mockStats} />);

    expect(screen.getByText('15')).toBeInTheDocument();
    expect(screen.getByText('42')).toBeInTheDocument();
    expect(screen.getByText('2')).toBeInTheDocument();
    expect(screen.getByText('96.5%')).toBeInTheDocument();
    expect(screen.getByText(/14.2m/i)).toBeInTheDocument();
  });

  it('labels current escalations and sample metrics', () => {
    renderWithTheme(<KpiStatsGrid stats={mockStats} />);
    expect(screen.getByText(/Currently escalated jobs/i)).toBeInTheDocument();
    expect(screen.getByText(/Demo first-pass yield/i)).toBeInTheDocument();
  });

  it('shows zero current escalations', () => {
    const zeroEscalations: ShopKpiStats = {
      ...mockStats,
      escalationsPendingCount: 0,
    };

    renderWithTheme(<KpiStatsGrid stats={zeroEscalations} />);
    expect(screen.getByText('0')).toBeInTheDocument();
  });
});
