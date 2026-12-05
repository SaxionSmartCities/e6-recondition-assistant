import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { theme } from '../../../theme/theme';
import JobQueueSection from './JobQueueSection';
import type { EscalationQueueItem, JobQueueItem } from '../../../models/landing';

const renderWithTheme = (ui: React.ReactElement) => {
  return render(<MantineProvider theme={theme}>{ui}</MantineProvider>);
};

describe('JobQueueSection', () => {
  const mockActiveJobs: JobQueueItem[] = [
    {
      jobId: 'JOB-2026-0001',
      deviceId: 'DEV-VAC-001',
      unuCategory: '0204',
      unuCategoryName: 'Vacuum Cleaners',
      currentSection: 'functional-test',
      status: 'IN_PROGRESS',
      assignedOperator: 'op_alex',
      startedAt: '2026-11-11T14:00:00Z',
      lastUpdated: '2026-11-11T14:30:00Z',
      elapsedMinutes: 30,
    },
  ];

  const mockEscalations: EscalationQueueItem[] = [
    {
      jobId: 'JOB-2026-0002',
      deviceId: 'DEV-COF-002',
      unuCategory: '0202',
      unuCategoryName: 'Coffee Machines & Kettles',
      currentSection: 'safety-inspection',
      status: 'ESCALATED',
      assignedOperator: 'op_maria',
      startedAt: '2026-11-11T12:00:00Z',
      lastUpdated: '2026-11-11T13:00:00Z',
      escalatedAt: '2026-11-11T13:00:00Z',
      escalationReason: 'Pressure release valve blocked',
      severity: 'HIGH',
    },
  ];

  const mockCompleted: JobQueueItem[] = [
    {
      jobId: 'JOB-2026-0003',
      deviceId: 'DEV-TOA-003',
      unuCategory: '0201',
      unuCategoryName: 'Toasters & Grills',
      currentSection: 'final-quality-gate',
      status: 'COMPLETED',
      assignedOperator: 'op_alex',
      startedAt: '2026-11-11T09:00:00Z',
      lastUpdated: '2026-11-11T09:30:00Z',
    },
  ];

  it('renders tab headers and active jobs table', () => {
    const handleResume = vi.fn();
    const handleReview = vi.fn();

    renderWithTheme(
      <JobQueueSection
        activeJobs={mockActiveJobs}
        escalations={mockEscalations}
        completedJobs={mockCompleted}
        currentPerspective="OPERATOR"
        onResumeJob={handleResume}
        onReviewEscalation={handleReview}
      />,
    );

    expect(screen.getByText(/Station Jobs/i)).toBeInTheDocument();
    expect(screen.getByText(/Escalations & Hard-Stops/i)).toBeInTheDocument();
    expect(screen.getByText('JOB-2026-0001')).toBeInTheDocument();

    const resumeBtn = screen.getByRole('button', { name: /Resume/i });
    fireEvent.click(resumeBtn);
    expect(handleResume).toHaveBeenCalledWith(mockActiveJobs[0]);
  });

  it('filters queue items when typing in search input', () => {
    renderWithTheme(
      <JobQueueSection
        activeJobs={mockActiveJobs}
        escalations={mockEscalations}
        completedJobs={mockCompleted}
        currentPerspective="OPERATOR"
        onResumeJob={vi.fn()}
        onReviewEscalation={vi.fn()}
      />,
    );

    const searchInput = screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i);
    fireEvent.change(searchInput, { target: { value: 'NONEXISTENT_BARCODE' } });

    expect(screen.queryByText('JOB-2026-0001')).not.toBeInTheDocument();
    expect(screen.getByText(/No active jobs/i)).toBeInTheDocument();
  });

  it('shows and searches the current section separately from the status', () => {
    const jobs = [{ ...mockActiveJobs[0], status: 'AWAITING_SUPERVISOR' as const, currentSectionKey: 'electrical', currentSection: 'Electrical checks' }];
    renderWithTheme(<JobQueueSection activeJobs={jobs} escalations={[]} completedJobs={[]} currentPerspective="OPERATOR" onResumeJob={vi.fn()} onReviewEscalation={vi.fn()} />);
    expect(screen.getByText('Electrical checks')).toBeInTheDocument();
    expect(screen.getByText('AWAITING SUPERVISOR')).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i), { target: { value: 'checks' } });
    expect(screen.getByText('JOB-2026-0001')).toBeInTheDocument();
    fireEvent.change(screen.getByPlaceholderText(/Search by Job ID, Device Barcode/i), { target: { value: 'electrical' } });
    expect(screen.getByText('JOB-2026-0001')).toBeInTheDocument();
  });

  it('uses the section key or an unavailable marker when the name is absent', () => {
    const jobs = [{ ...mockActiveJobs[0], currentSection: null, currentSectionKey: 'inspection' }, { ...mockActiveJobs[0], jobId: 'JOB-2', currentSection: null, currentSectionKey: null }];
    renderWithTheme(<JobQueueSection activeJobs={jobs} escalations={[]} completedJobs={[]} currentPerspective="OPERATOR" onResumeJob={vi.fn()} onReviewEscalation={vi.fn()} />);
    expect(screen.getByText('inspection')).toBeInTheDocument();
    expect(screen.getByText('—')).toBeInTheDocument();
  });

  it('labels the first-25 limit on each live queue and shows unavailable escalation time', () => {
    const escalations = [{ ...mockEscalations[0], escalatedAt: undefined }];
    renderWithTheme(<JobQueueSection activeJobs={mockActiveJobs} escalations={escalations} completedJobs={mockCompleted} currentPerspective="OPERATOR" onResumeJob={vi.fn()} onReviewEscalation={vi.fn()} />);
    const notice = /first 25 jobs.*search/i;
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
    fireEvent.click(screen.getByRole('tab', { name: /Escalations/i }));
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
    expect(screen.getByText('Unavailable')).toBeVisible();
    fireEvent.click(screen.getByRole('tab', { name: /Completed/i }));
    expect(within(screen.getByRole('tabpanel')).getByText(notice)).toBeVisible();
  });
});
