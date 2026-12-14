import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { IDBFactory } from 'fake-indexeddb';
import { AxiosError } from 'axios';
import { workflowService } from '../../services/workflow.service';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { EvidenceLinks } from './EvidenceLinks';
import { theme } from '../../theme/theme';

const wrapper = ({ children }: { children: ReactNode }) => <MantineProvider theme={theme}>{children}</MantineProvider>;

afterEach(() => { cleanup(); vi.restoreAllMocks(); vi.unstubAllEnvs(); localStorage.clear(); });

it('shows public links for associated evidence and refreshes on revision change', async () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/photos/');
  const original = { evidenceId: 'id', context: 'DEFECT', filePath: '/one.png', actorIssuer: 'issuer', actorSubject: 'user', recordedAt: '2026-01-01' } as const;
  const evidence = vi.spyOn(workflowService, 'evidenceHistory').mockImplementation(async () => ({ revision: evidence.mock.calls.length, canCorrect: false, items: [{ original, current: original, corrections: [] }] }) as never);
  const view = render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  fireEvent.click(await screen.findByRole('button', { name: /Defect - user/i }));
  expect((await screen.findAllByRole('link'))[0]).toHaveAttribute('href', 'https://files.example.test/photos/one.png');
  expect(screen.getByText('Anyone with a photo link can access it.')).toBeInTheDocument();
  view.rerender(<EvidenceLinks jobId={1} revision={2} />);
  await waitFor(() => expect(evidence).toHaveBeenCalledTimes(2));
  expect(await screen.findByRole('button', { name: /Defect - user/i })).toBeInTheDocument();
});

it('reports lookup errors without preventing workflow actions', async () => {
  vi.spyOn(workflowService, 'evidenceHistory').mockRejectedValue(new Error('offline'));
  render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  expect(await screen.findByRole('alert')).toHaveTextContent('Could not load associated photos.');
});

it('does not display history from a different revision', async () => {
  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({ revision: 2, canCorrect: true, items: [] });
  render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  expect(await screen.findByRole('alert')).toBeInTheDocument();
});

it('requires permission and a nonblank reason, stages the photo and retries the exact correction', async () => {
  Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: new IDBFactory() });
  Object.defineProperty(navigator, 'locks', { configurable: true, value: { request: async (_name: string, _options: unknown, callback: (lock: object) => unknown) => callback({}) } });
  const original = { evidenceId: 'original', context: 'DEFECT', filePath: 'one.png', actorIssuer: 'issuer', actorSubject: 'user', recordedAt: '2026-01-01' } as const;
  const history = vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({ revision: 1, canCorrect: false, items: [{ original, current: original, corrections: [] }] } as never);
  const view = render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  await screen.findByText('Defect');
  expect(screen.queryByText('Correct photo')).not.toBeInTheDocument();
  history.mockResolvedValue({ revision: 2, canCorrect: true, items: [{ original, current: original, corrections: [] }] } as never);
  view.rerender(<EvidenceLinks jobId={1} revision={2} />);
  const button = await screen.findByRole('button', { name: 'Correct photo' });
  fireEvent.click(button);
  const submitButton = await screen.findByRole('button', { name: 'Submit correction' });
  expect(submitButton).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Choose or capture photos'), { target: { files: [new File(['photo'], 'photo.png', { type: 'image/png' })] } });
  expect(submitButton).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Correction reason'), { target: { value: '  wrong photo  ' } });
  expect(submitButton).toBeEnabled();
  const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockResolvedValue({ revision: 3 } as never);
  const correct = vi.spyOn(workflowService, 'correctEvidence').mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ revision: 4 } as never);
  fireEvent.click(submitButton);
  await waitFor(() => expect(correct).toHaveBeenCalledTimes(1));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Retry photo correction' })).toBeEnabled());
  fireEvent.click(await screen.findByText('Retry photo correction'));
  await waitFor(() => expect(correct).toHaveBeenCalledTimes(2));
  expect(stage).toHaveBeenCalledTimes(1);
  expect(correct.mock.calls[0]).toEqual(correct.mock.calls[1]);
  expect(correct.mock.calls[0][1]).toMatchObject({ revision: 3, originalId: 'original', currentId: 'original', reason: 'wrong photo' });
  await waitFor(() => expect(localStorage.getItem('restricted-workflow-correction:1')).toBeNull());
});

it('keeps a conflicting saved correction until explicitly cleared', async () => {
  Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: new IDBFactory() });
  Object.defineProperty(navigator, 'locks', { configurable: true, value: { request: async (_name: string, _options: unknown, callback: (lock: object) => unknown) => callback({}) } });
  localStorage.setItem('restricted-workflow-correction:1', JSON.stringify({ request: { revision: 2 }, photo: { id: 'photo' }, staged: true }));
  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({ revision: 1, canCorrect: false, items: [] });
  vi.spyOn(workflowService, 'correctEvidence').mockRejectedValue(new AxiosError('conflict', undefined, undefined, undefined, { status: 409 } as never));
  const reload = vi.fn();
  render(<EvidenceLinks jobId={1} revision={1} onReload={reload} />, { wrapper });
  fireEvent.click(screen.getByText('Retry photo correction'));
  fireEvent.click(await screen.findByText('I investigated; clear the conflicting request and reload'));
  await waitFor(() => expect(reload).toHaveBeenCalled());
  expect(localStorage.getItem('restricted-workflow-correction:1')).toBeNull();
});

it('recovers the same photo and staging revision after an uncertain upload and remount', async () => {
  Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: new IDBFactory() });
  Object.defineProperty(navigator, 'locks', { configurable: true, value: { request: async (_name: string, _options: unknown, callback: (lock: object) => unknown) => callback({}) } });
  const original = { evidenceId: 'original', context: 'FINAL', filePath: 'one.png', actorIssuer: 'issuer', actorSubject: 'user', recordedAt: '2026-01-01' } as const;
  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({ revision: 1, canCorrect: true, items: [{ original, current: original, corrections: [] }] } as never);
  const stage = vi.spyOn(workflowService, 'stageJobEvidence').mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ revision: 2 } as never);
  const correct = vi.spyOn(workflowService, 'correctEvidence').mockResolvedValue({ revision: 3 } as never);
  const view = render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  fireEvent.click(await screen.findByRole('button', { name: 'Correct photo' }));
  fireEvent.change(await screen.findByLabelText('Choose or capture photos'), { target: { files: [new File(['photo'], 'photo.png', { type: 'image/png' })] } });
  fireEvent.change(screen.getByLabelText('Correction reason'), { target: { value: 'replacement' } });
  fireEvent.click(screen.getByRole('button', { name: 'Submit correction' }));
  await waitFor(() => expect(stage).toHaveBeenCalledTimes(1));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Retry photo correction' })).toBeEnabled());
  view.unmount();
  render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  fireEvent.click(screen.getByText('Retry photo correction'));
  await waitFor(() => expect(correct).toHaveBeenCalledTimes(1));
  expect(stage.mock.calls[0].slice(0, 4)).toEqual(stage.mock.calls[1].slice(0, 4));
  expect(stage.mock.calls[1][4].name).toBe('photo.png');
  expect(correct.mock.calls[0][1].revision).toBe(2);
});

it('displays single thumbnail for uncorrected evidence using actorDisplayName and opens preview modal', async () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/photos/');
  const original = {
    evidenceId: 'id-1',
    context: 'DEFECT',
    filePath: '/defect.png',
    actorIssuer: 'https://auth.example.test/realms/test',
    actorSubject: 'user-sub-123',
    actorDisplayName: 'Jane Operator',
    recordedAt: '2026-01-01 10:00:00',
  } as const;
  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
    revision: 1,
    canCorrect: false,
    items: [{ original, current: original, corrections: [] }],
  } as never);
  render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  expect(await screen.findByText('Jane Operator')).toBeInTheDocument();
  expect(screen.queryByText('Original')).not.toBeInTheDocument();
  expect(screen.queryByText('Current')).not.toBeInTheDocument();
  expect(screen.queryByText('user-sub-123')).not.toBeInTheDocument();

  const thumbButton = screen.getByRole('button', { name: /Defect - Jane Operator/i });
  fireEvent.click(thumbButton);
  expect(await screen.findByRole('dialog')).toBeInTheDocument();
  expect(screen.getByText('Jane Operator — 2026-01-01 10:00:00')).toBeInTheDocument();
});

it('displays both original and current thumbnails with badges and correction details when corrected', async () => {
  vi.stubEnv('VITE_FILE_SYSTEM_URL', 'https://files.example.test/photos/');
  const original = {
    evidenceId: 'id-orig',
    context: 'DEFECT',
    filePath: '/orig.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'sub-1',
    actorDisplayName: 'First Operator',
    recordedAt: '2026-01-01',
  } as const;
  const current = {
    evidenceId: 'id-curr',
    context: 'DEFECT',
    filePath: '/curr.png',
    actorIssuer: 'issuer-2',
    actorSubject: 'sub-2',
    actorDisplayName: 'Second Operator',
    recordedAt: '2026-01-02',
  } as const;
  const correction = {
    id: 10,
    replacement: current,
    actorIssuer: 'issuer-2',
    actorSubject: 'sub-2',
    actorDisplayName: 'Second Operator',
    reason: 'Blurry photo',
    recordedAt: '2026-01-02',
  } as const;
  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
    revision: 1,
    canCorrect: false,
    items: [{ original, current, corrections: [correction] }],
  } as never);
  render(<EvidenceLinks jobId={1} revision={1} />, { wrapper });
  expect(await screen.findByText('Original')).toBeInTheDocument();
  expect(screen.getByText('Current')).toBeInTheDocument();
  expect(screen.getByText(/Blurry photo/)).toBeInTheDocument();
  expect(screen.getByText('First Operator')).toBeInTheDocument();
  expect(screen.getAllByText('Second Operator').length).toBeGreaterThanOrEqual(1);
  expect(screen.queryByRole('link', { name: 'Open photo' })).not.toBeInTheDocument();

  // Clicking thumbnail opens modal where Open photo link is present
  fireEvent.click(screen.getByRole('button', { name: /Defect - First Operator/i }));
  expect(await screen.findByRole('dialog')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Open photo' })).toBeInTheDocument();
});

it('displays rule display name in the header for defect photos when payload is available', async () => {
  const payload = {
    formatVersion: 3,
    sections: [
      {
        occurrenceId: 'occ-screen',
        displayName: 'Screen Section',
        rules: [
          { ruleId: 'rule-screen-cracks', displayName: 'Check Screen Cracks' },
          { ruleId: 'rule-screen-pixels', displayName: 'Dead Pixels' },
        ],
      },
      {
        occurrenceId: 'occ-housing',
        displayName: 'Housing Section',
        rules: [
          { ruleId: 'rule-housing-scratches', displayName: 'Check Scratches' },
        ],
      },
    ],
  } as never;

  const defect1 = {
    evidenceId: 'ev-1',
    context: 'DEFECT',
    filePath: '/defect1.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'user-1',
    actorDisplayName: 'Operator 1',
    recordedAt: '2026-01-01',
    cursor: { occurrenceId: 'occ-screen', ruleId: 'rule-screen-cracks' },
  } as const;

  const defect2 = {
    evidenceId: 'ev-2',
    context: 'DEFECT',
    filePath: '/defect2.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'user-1',
    actorDisplayName: 'Operator 1',
    recordedAt: '2026-01-01',
    cursor: { occurrenceId: 'occ-housing', ruleId: 'rule-housing-scratches' },
  } as const;

  const intake = {
    evidenceId: 'ev-3',
    context: 'INTAKE',
    filePath: '/intake.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'user-1',
    actorDisplayName: 'Operator 1',
    recordedAt: '2026-01-01',
    cursor: { occurrenceId: 'occ-screen', ruleId: 'rule-screen-cracks' },
  } as const;

  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
    revision: 1,
    canCorrect: true,
    items: [
      { original: defect1, current: defect1, corrections: [] },
      { original: defect2, current: defect2, corrections: [] },
      { original: intake, current: intake, corrections: [] },
    ],
  } as never);

  render(<EvidenceLinks jobId={1} revision={1} payload={payload} />, { wrapper });

  expect(await screen.findByText('Defect — Check Screen Cracks')).toBeInTheDocument();
  expect(screen.getByText('Defect — Check Scratches')).toBeInTheDocument();
  expect(screen.getByText('Intake')).toBeInTheDocument();

  // Thumbnail buttons use the formatted header label
  const defectButton = screen.getByRole('button', { name: /Defect — Check Screen Cracks - Operator 1/i });
  fireEvent.click(defectButton);
  const dialog = await screen.findByRole('dialog');
  expect(within(dialog).getByText('Defect — Check Screen Cracks')).toBeInTheDocument();
});

it('displays rule display name in correction modal title for defect photos', async () => {
  const payload = {
    formatVersion: 3,
    sections: [
      {
        occurrenceId: 'occ-screen',
        displayName: 'Screen Section',
        rules: [
          { ruleId: 'rule-screen-cracks', displayName: 'Check Screen Cracks' },
        ],
      },
    ],
  } as never;

  const defect = {
    evidenceId: 'ev-1',
    context: 'DEFECT',
    filePath: '/defect1.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'user-1',
    actorDisplayName: 'Operator 1',
    recordedAt: '2026-01-01',
    cursor: { occurrenceId: 'occ-screen', ruleId: 'rule-screen-cracks' },
  } as const;

  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
    revision: 1,
    canCorrect: true,
    items: [
      { original: defect, current: defect, corrections: [] },
    ],
  } as never);

  render(<EvidenceLinks jobId={1} revision={1} payload={payload} />, { wrapper });

  const correctButton = await screen.findByRole('button', { name: 'Correct photo' });
  fireEvent.click(correctButton);
  expect(await screen.findByText('Correct photo — Defect — Check Screen Cracks')).toBeInTheDocument();
});

it('falls back to standard Defect header when rule or payload is not available', async () => {
  const defectWithoutCursor = {
    evidenceId: 'ev-1',
    context: 'DEFECT',
    filePath: '/defect1.png',
    actorIssuer: 'issuer-1',
    actorSubject: 'user-1',
    recordedAt: '2026-01-01',
  } as const;

  vi.spyOn(workflowService, 'evidenceHistory').mockResolvedValue({
    revision: 1,
    canCorrect: false,
    items: [
      { original: defectWithoutCursor, current: defectWithoutCursor, corrections: [] },
    ],
  } as never);

  render(<EvidenceLinks jobId={1} revision={1} payload={null} />, { wrapper });

  expect(await screen.findByText('Defect')).toBeInTheDocument();
  expect(screen.queryByText(/Defect —/)).not.toBeInTheDocument();
});
