import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { MantineProvider } from '@mantine/core';
import type Keycloak from 'keycloak-js';
import { theme } from '../../theme/theme';
import LandingPage from './LandingPage';
import OidcUser from '../../models/oidc-user';
import * as AuthModule from '../../context/useAuth';
import { workflowService } from '../../services/workflow.service';
import { DASHBOARD_STATS, dashboardJob, escalatedJob } from './test/dashboard-fixtures';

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

const mockAuth = (user: OidcUser | null, loading = false, initialized = true) =>
  vi.spyOn(AuthModule, 'useAuth').mockReturnValue({
    user,
    login: vi.fn(),
    logout: vi.fn(),
    register: vi.fn(),
    refresh: vi.fn(),
    loading,
    initialized,
    initAuth: vi.fn().mockResolvedValue(true),
    keycloak: {} as unknown as Keycloak,
    hasValidToken: vi.fn().mockReturnValue(user != null),
  });

const ACTIVE_JOBS = [
  dashboardJob(),
  dashboardJob({ jobId: 895, deviceIdentifier: 'DEV-IRN-1088', operatorDisplayName: 'Maria Operator' }),
];
const ESCALATIONS = [escalatedJob()];
const COMPLETED = [dashboardJob({ jobId: 865, status: 'COMPLETED', currentSectionKey: null, currentSectionName: null })];

describe('LandingPage Integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    mockNavigate.mockReset();
    vi.spyOn(workflowService, 'list').mockResolvedValue([]);
    vi.spyOn(workflowService, 'getKpiStats').mockResolvedValue(DASHBOARD_STATS);
    vi.spyOn(workflowService, 'getActiveJobs').mockResolvedValue(ACTIVE_JOBS);
    vi.spyOn(workflowService, 'getEscalations').mockResolvedValue(ESCALATIONS);
    vi.spyOn(workflowService, 'getRecentCompleted').mockResolvedValue(COMPLETED);
  });

  it('navigates to workflow start when resuming with an empty active queue', async () => {
    mockAuth(new OidcUser({ name: 'Operator User', roles: ['operator'] }));
    vi.spyOn(workflowService, 'getActiveJobs').mockResolvedValue([]);
    renderLandingPage();
    fireEvent.click(await screen.findByRole('button', { name: /Resume In-Progress/i }));
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs');
  });

  it('renders LandingHero for unauthenticated visitors', () => {
    mockAuth(null);
    renderLandingPage();
    expect(screen.getByText(/Standardized, Traceable & Guided Reconditioning/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign In via Keycloak IAM/i })).toBeInTheDocument();
    expect(screen.queryByText(/Perspective:/i)).not.toBeInTheDocument();
  });

  it('renders loader while authentication is initializing', () => {
    mockAuth(null, false, false);
    renderLandingPage();
    expect(screen.getByLabelText(/Please wait\.\.\./i)).toBeInTheDocument();
    expect(screen.queryByText(/Standardized, Traceable & Guided Reconditioning/i)).not.toBeInTheDocument();
  });

  it('renders loader while authentication is loading', () => {
    mockAuth(null, true, false);
    renderLandingPage();
    expect(screen.getByLabelText(/Please wait\.\.\./i)).toBeInTheDocument();
    expect(screen.queryByText(/Standardized, Traceable & Guided Reconditioning/i)).not.toBeInTheDocument();
  });

  it('renders operator dashboard from the served queues and counts', async () => {
    mockAuth(new OidcUser({ name: 'Maria Operator', email: 'maria@recondition.org', roles: ['operator'] }));
    renderLandingPage();
    expect(await screen.findByText(/Closed jobs \(all outcomes\)/i)).toBeInTheDocument();
    expect(screen.getByText('28')).toBeInTheDocument();
    expect((await screen.findAllByText('DEV-IRN-1088'))[0]).toBeInTheDocument();
    expect(workflowService.getKpiStats).toHaveBeenCalledWith();
    expect(workflowService.getActiveJobs).toHaveBeenCalledWith();
    expect(workflowService.getEscalations).toHaveBeenCalledWith();
    expect(workflowService.getRecentCompleted).toHaveBeenCalledWith();
    expect(screen.getAllByRole('button', { name: /Scan \/ Intake Device/i }).length).toBeGreaterThan(0);
  });

  it('shows dashboard unavailability rather than empty queues', async () => {
    mockAuth(new OidcUser({ name: 'Operator', roles: ['operator'] }));
    vi.spyOn(workflowService, 'getKpiStats').mockRejectedValue(
      new Error('This dashboard feature is not available yet.'),
    );
    renderLandingPage();
    expect(await screen.findByText('This dashboard feature is not available yet.')).toBeInTheDocument();
    expect(screen.queryByText('Closed jobs (all outcomes)')).not.toBeInTheDocument();
    expect(screen.queryByText('No active jobs in queue.')).not.toBeInTheDocument();
  });

  it('opens active jobs on the workflow page', async () => {
    mockAuth(new OidcUser({ name: 'Technician', roles: ['technician'] }));
    renderLandingPage();
    await screen.findByText(/Closed jobs \(all outcomes\)/i);
    fireEvent.click(screen.getByRole('tab', { name: /Station Jobs/i }));
    fireEvent.click(
      (await screen.findByText('895')).closest('tr')!.querySelector('button')!,
    );
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs/895');
  });

  it('navigates to workflow start when scan intake action is clicked', async () => {
    mockAuth(new OidcUser({ name: 'Maria Operator', roles: ['operator'] }));
    renderLandingPage();
    await waitFor(() => expect(screen.getByText(/Maria Operator/i)).toBeInTheDocument());
    fireEvent.click(screen.getAllByRole('button', { name: /Scan \/ Intake Device/i })[0]);
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs');
  });

  const openReview = async () => {
    await screen.findByText(/Closed jobs \(all outcomes\)/i);
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    const panel = await screen.findByRole('tabpanel');
    fireEvent.click(within(panel).getByRole('button', { name: /Review & Resolve/i }));
    return screen.findByRole('dialog');
  };

  it.each(['technician', 'supervisor', 'administrator'])(
    'lets a %s apply a review decision through the workflow API and reloads the dashboard',
    async (role) => {
      mockAuth(new OidcUser({ name: 'Reviewer', roles: [role] }));
      const review = vi.spyOn(workflowService, 'review').mockResolvedValue({} as never);
      renderLandingPage();
      const dialog = await openReview();
      fireEvent.click(within(dialog).getByRole('radio', { name: /Scrap device/ }));
      fireEvent.change(within(dialog).getByLabelText(/Justification/), {
        target: { value: ' Housing cracked ' },
      });
      fireEvent.click(within(dialog).getByRole('button', { name: /Apply review decision/i }));
      await waitFor(() =>
        expect(review).toHaveBeenCalledWith(884, {
          revision: 4,
          decision: 'SCRAP_DEVICE',
          justification: 'Housing cracked',
        }),
      );
      await waitFor(() => expect(workflowService.getEscalations).toHaveBeenCalledTimes(2));
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    },
    30000,
  );

  it('shows escalation details to operators without resolution controls', async () => {
    mockAuth(new OidcUser({ name: 'Operator', roles: ['operator'] }));
    const review = vi.spyOn(workflowService, 'review');
    renderLandingPage();
    const dialog = await openReview();
    expect(within(dialog).getByText(/Only a technician, supervisor or administrator/i)).toBeInTheDocument();
    expect(within(dialog).queryByRole('button', { name: /Apply review decision/i })).not.toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: /Open job/i }));
    expect(mockNavigate).toHaveBeenCalledWith('/workflow-jobs/884');
    expect(review).not.toHaveBeenCalled();
  });

  it('keeps the review open and explains a rejected decision', async () => {
    mockAuth(new OidcUser({ name: 'Supervisor', roles: ['supervisor'] }));
    vi.spyOn(workflowService, 'review').mockRejectedValue({ isAxiosError: true, response: { status: 409 } });
    renderLandingPage();
    const dialog = await openReview();
    fireEvent.change(within(dialog).getByLabelText(/Justification/), { target: { value: 'Retest' } });
    fireEvent.click(within(dialog).getByRole('button', { name: /Apply review decision/i }));
    expect(await within(dialog).findByText(/no longer current/)).toBeInTheDocument();
    expect(workflowService.getEscalations).toHaveBeenCalledTimes(1);
  });

  it('switches to technical review tab when Diagnose Devices quick action is clicked', async () => {
    mockAuth(new OidcUser({ name: 'Technician', roles: ['technician'] }));
    const techJobs = [
      dashboardJob({ jobId: 701, deviceIdentifier: 'DEV-REP-701', status: 'REPAIR' }),
      dashboardJob({ jobId: 702, deviceIdentifier: 'DEV-REV-702', status: 'TECH_REVIEW' }),
    ];
    vi.spyOn(workflowService, 'getActiveJobs').mockResolvedValue(techJobs);
    renderLandingPage();
    expect(await screen.findByText(/Closed jobs \(all outcomes\)/i)).toBeInTheDocument();
    const diagnoseButton = await screen.findByRole('button', { name: /Diagnose/i });
    fireEvent.click(diagnoseButton);
    const panel = await screen.findByRole('tabpanel');
    expect(within(panel).getByText('701')).toBeInTheDocument();
    expect(within(panel).getByText('702')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-REP-701')).toBeInTheDocument();
    expect(within(panel).getByText('DEV-REV-702')).toBeInTheDocument();
  });
});
