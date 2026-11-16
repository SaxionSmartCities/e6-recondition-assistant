import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import StationHeader from './StationHeader';
import OidcUser from '../../../models/oidc-user';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('StationHeader', () => {
  it('renders user greeting, initials, and station details', () => {
    const user = new OidcUser({
      name: 'Alex Operator',
      email: 'alex@recondition.org',
      roles: ['operator'],
    });

    const handleChange = vi.fn();

    renderWithTheme(
      <StationHeader
        user={user}
        currentPerspective="OPERATOR"
        onPerspectiveChange={handleChange}
        facilityName="Main Repair Hub"
        stationId="STATION-04"
      />,
    );

    expect(screen.getByText(/Alex Operator/i)).toBeInTheDocument();
    expect(screen.getByText('AO')).toBeInTheDocument();
    expect(screen.getByText(/Main Repair Hub/i)).toBeInTheDocument();
    expect(screen.getByText(/STATION-04/i)).toBeInTheDocument();
  });

  it('allows supervisors to switch perspective', () => {
    const supervisor = new OidcUser({
      name: 'Elena Supervisor',
      email: 'elena@recondition.org',
      roles: ['supervisor', 'operator'],
    });

    const handleChange = vi.fn();

    renderWithTheme(
      <StationHeader
        user={supervisor}
        currentPerspective="SUPERVISOR"
        onPerspectiveChange={handleChange}
      />,
    );

    // Should render perspective options
    const operatorButton = screen.getByText('Operator');
    expect(operatorButton).toBeInTheDocument();

    fireEvent.click(operatorButton);
    expect(handleChange).toHaveBeenCalledWith('OPERATOR');
  });
});
