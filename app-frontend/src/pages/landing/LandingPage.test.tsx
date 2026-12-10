import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type Keycloak from 'keycloak-js';
import { theme } from '../../theme/theme';
import LandingPage from './LandingPage';
import OidcUser from '../../models/oidc-user';
import * as AuthModule from '../../context/useAuth';
import { jobsService, MOCK_KPI_STATS, MOCK_ACTIVE_JOBS, MOCK_ESCALATIONS, MOCK_RECENT_COMPLETED } from '../../services/jobs.service';
import { workflowService } from '../../services/workflow.service';

const mockNavigate = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  };
});

const renderLandingPage = () => {
  return render(
    <MemoryRouter>
      <MantineProvider theme={theme}>
        <LandingPage />
      </MantineProvider>
    </MemoryRouter>,
  );
};

describe('LandingPage Integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    mockNavigate.mockReset();
    vi.spyOn(workflowService, 'list').mockResolvedValue([]);
    vi.spyOn(jobsService, 'getKpiStats').mockResolvedValue(MOCK_KPI_STATS);
    vi.spyOn(jobsService, 'getActiveJobs').mockResolvedValue(MOCK_ACTIVE_JOBS);
    vi.spyOn(jobsService, 'getEscalations').mockResolvedValue(MOCK_ESCALATIONS);
    vi.spyOn(jobsService, 'getRecentCompleted').mockResolvedValue(MOCK_RECENT_COMPLETED);
  });

  it('navigates to workflow start when resuming with an empty active queue', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: new OidcUser({ name: 'Operator User', roles: ['operator'] }),
      login: vi.fn(), logout: vi.fn(), register: vi.fn(), refresh: vi.fn(),
      loading: false, initialized: true, initAuth: vi.fn().mockResolvedValue(true),
      keycloak: {} as unknown as Keycloak, hasValidToken: vi.fn().mockReturnValue(true),
    });
    vi.spyOn(jobsService, 'getActiveJobs').mockResolvedValue([]);
    renderLandingPage();
    const resumeBtn = await screen.findByRole('button', { name: /Resume In-Progress/i });
    fireEvent.click(resumeBtn);
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs');
  });

  it('renders LandingHero for unauthenticated visitors', () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: null,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: {} as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(false),
    });

    renderLandingPage();

    expect(
      screen.getByText(/Standardized, Traceable & Guided Reconditioning/i),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign In via Keycloak IAM/i })).toBeInTheDocument();
    expect(screen.queryByText(/Perspective:/i)).not.toBeInTheDocument();
  });

  it('renders operator dashboard when logged in as operator', async () => {
    const getKpiStats = vi.spyOn(jobsService, 'getKpiStats');
    const getActiveJobs = vi.spyOn(jobsService, 'getActiveJobs');
    const getEscalations = vi.spyOn(jobsService, 'getEscalations');
    const getRecentCompleted = vi.spyOn(jobsService, 'getRecentCompleted');
    const operatorUser = new OidcUser({
      name: 'Maria Operator',
      email: 'maria@recondition.org',
      roles: ['operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: operatorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Maria Operator/i)).toBeInTheDocument();
    });

    expect(screen.getByText(/Active Jobs/i)).toBeInTheDocument();
    expect(await screen.findByText(/Closed jobs \(all outcomes\)/i)).toBeInTheDocument();
    expect(getKpiStats).toHaveBeenCalledWith();
    expect(getActiveJobs).toHaveBeenCalledWith();
    expect(getEscalations).toHaveBeenCalledWith();
    expect(getRecentCompleted).toHaveBeenCalledWith();

    const scanButtons = screen.getAllByRole('button', { name: /Scan \/ Intake Device/i });
    expect(scanButtons.length).toBeGreaterThan(0);
  });

  it('shows dashboard unavailability rather than empty queues or sample metrics', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: new OidcUser({ name: 'Operator', roles: ['operator'] }),
      login: vi.fn(), logout: vi.fn(), register: vi.fn(), refresh: vi.fn(),
      loading: false, initialized: true, initAuth: vi.fn().mockResolvedValue(true),
      keycloak: {} as unknown as Keycloak, hasValidToken: vi.fn().mockReturnValue(true),
    });
    vi.spyOn(jobsService, 'getKpiStats').mockRejectedValue(new Error('This dashboard feature is not available yet.'));
    renderLandingPage();
    expect(await screen.findByText('This dashboard feature is not available yet.')).toBeInTheDocument();
    expect(screen.queryByText('Closed jobs (all outcomes)')).not.toBeInTheDocument();
    expect(screen.queryByText('No active jobs in queue.')).not.toBeInTheDocument();
  });

  it('opens live escalations on the workflow page but never opens sample IDs', async () => {
    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: new OidcUser({ name: 'Technician', roles: ['technician'] }),
      login: vi.fn(), logout: vi.fn(), register: vi.fn(), refresh: vi.fn(),
      loading: false, initialized: true, initAuth: vi.fn().mockResolvedValue(true),
      keycloak: {} as unknown as Keycloak, hasValidToken: vi.fn().mockReturnValue(true),
    });
    vi.spyOn(jobsService, 'getEscalations').mockResolvedValue([{ ...MOCK_ESCALATIONS[0], jobId: 123 }]);
    renderLandingPage();
    await screen.findByText(/Closed jobs \(all outcomes\)/i);
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    fireEvent.click((await screen.findByText('123')).closest('tr')!.querySelector('button')!);
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs/123');
    mockNavigate.mockClear();
    fireEvent.click(screen.getByRole('tab', { name: /Station Jobs/i }));
    fireEvent.click((await screen.findByText(String(MOCK_ACTIVE_JOBS[0].jobId))).closest('tr')!.querySelector('button')!);
    expect(mockNavigate).not.toHaveBeenCalled();
  });

  it('renders supervisor dashboard with escalation priority when logged in as supervisor', async () => {
    const supervisorUser = new OidcUser({
      name: 'Elena Supervisor',
      email: 'elena@recondition.org',
      roles: ['supervisor', 'operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: supervisorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Elena Supervisor/i)).toBeInTheDocument();
    });

    expect(await screen.findByText(/Escalations Pending/i)).toBeInTheDocument();
    const reviewBtn = screen.getByRole('button', { name: /Review & Resolve/i });
    expect(reviewBtn).toBeInTheDocument();
  });

  it('navigates to workflow start when scan intake action is clicked', async () => {
    const operatorUser = new OidcUser({
      name: 'Maria Operator',
      email: 'maria@recondition.org',
      roles: ['operator'],
    });

    vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
      user: operatorUser,
      login: vi.fn(),
      logout: vi.fn(),
      register: vi.fn(),
      refresh: vi.fn(),
      loading: false,
      initialized: true,
      initAuth: vi.fn().mockResolvedValue(true),
      keycloak: { token: 'mock-token' } as unknown as Keycloak,
      hasValidToken: vi.fn().mockReturnValue(true),
    });

    renderLandingPage();

    await waitFor(() => {
      expect(screen.getByText(/Maria Operator/i)).toBeInTheDocument();
    });

    const scanButtons = screen.getAllByRole('button', { name: /Scan \/ Intake Device/i });
    fireEvent.click(scanButtons[0]);

    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs');
  });

  it.each(['technician', 'supervisor', 'administrator', 'operator'])(
    'uses the authenticated %s role for escalation resolution',
    async (role) => {
      const user = new OidcUser({ name: 'Test User', roles: [role] });
      vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
        user, login: vi.fn(), logout: vi.fn(), register: vi.fn(), refresh: vi.fn(),
        loading: false, initialized: true, initAuth: vi.fn().mockResolvedValue(true),
        keycloak: {} as unknown as Keycloak, hasValidToken: vi.fn().mockReturnValue(true),
      });
      const resolve = vi.spyOn(jobsService, 'resolveEscalation').mockRejectedValue({
        isAxiosError: true, response: { status: 403 },
      });
      renderLandingPage();
      await screen.findByText(/Closed jobs \(all outcomes\)/i);
      fireEvent.click(screen.getByRole('button', { name: 'Open sample escalation' }));
      if (role === 'operator') {
        expect(screen.queryByRole('button', { name: /Confirm & Apply/i })).not.toBeInTheDocument();
        expect(resolve).not.toHaveBeenCalled();
      } else {
        fireEvent.change(screen.getByPlaceholderText(/Document technical reasoning/i), { target: { value: 'Verified repair' } });
        fireEvent.change(screen.getByLabelText('Instructions for operator (optional)'), { target: { value: '  Check the cable  ' } });
        fireEvent.click(screen.getByRole('button', { name: /Confirm & Apply/i }));
        await waitFor(() => expect(screen.queryByRole('button', { name: /Confirm & Apply/i })).not.toBeInTheDocument());
        expect(resolve).not.toHaveBeenCalled();
      }
    },
    30000
  );
});
