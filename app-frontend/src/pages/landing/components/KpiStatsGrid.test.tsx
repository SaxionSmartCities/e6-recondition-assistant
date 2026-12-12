import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import KpiStatsGrid from './KpiStatsGrid';
import { DASHBOARD_STATS } from '../test/dashboard-fixtures';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('KpiStatsGrid', () => {
  it('renders the served counts only', () => {
    renderWithTheme(<KpiStatsGrid stats={DASHBOARD_STATS} />);
    expect(screen.getByText('12')).toBeInTheDocument();
    expect(screen.getByText('28')).toBeInTheDocument();
    expect(screen.getByText('3')).toBeInTheDocument();
    expect(screen.getByText('Closed jobs (all outcomes)')).toBeInTheDocument();
    expect(screen.getByText(/Currently escalated jobs/i)).toBeInTheDocument();
    expect(screen.queryByText(/yield|cycle time|demo/i)).not.toBeInTheDocument();
  });

  it('shows zero current escalations', () => {
    renderWithTheme(<KpiStatsGrid stats={{ ...DASHBOARD_STATS, escalated: 0 }} />);
    expect(screen.getByText('0')).toBeInTheDocument();
  });

  it('shows placeholders while loading', () => {
    const { container } = renderWithTheme(<KpiStatsGrid stats={null} loading />);
    expect(screen.queryByText('Active Jobs')).not.toBeInTheDocument();
    expect(container.querySelectorAll('.mantine-Skeleton-root').length).toBeGreaterThan(0);
  });
});
