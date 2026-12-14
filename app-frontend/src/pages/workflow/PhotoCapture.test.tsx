import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MantineProvider } from '@mantine/core';
import { PhotoCapture, type Photo } from './PhotoCapture';
import { theme } from '../../theme/theme';

const wrapper = ({ children }: { children: ReactNode }) => (
  <MantineProvider theme={theme}>{children}</MantineProvider>
);

describe('PhotoCapture', () => {
  let mockTrack: { kind: string; stop: ReturnType<typeof vi.fn>; getSettings: ReturnType<typeof vi.fn> };
  let mockStream: { getTracks: ReturnType<typeof vi.fn>; getVideoTracks: ReturnType<typeof vi.fn> };
  let originalMediaDevices: MediaDevices | undefined;

  beforeEach(() => {
    mockTrack = {
      kind: 'video',
      stop: vi.fn(),
      getSettings: vi.fn(() => ({ deviceId: 'cam-1' })),
    };
    mockStream = {
      getTracks: vi.fn(() => [mockTrack]),
      getVideoTracks: vi.fn(() => [mockTrack]),
    };

    originalMediaDevices = navigator.mediaDevices;

    const mockMediaDevices = {
      getUserMedia: vi.fn().mockResolvedValue(mockStream),
      enumerateDevices: vi.fn().mockResolvedValue([
        { deviceId: 'cam-1', kind: 'videoinput', label: 'Front Camera' },
        { deviceId: 'cam-2', kind: 'videoinput', label: 'Back Inspection Camera' },
      ]),
    };

    Object.defineProperty(navigator, 'mediaDevices', {
      writable: true,
      configurable: true,
      value: mockMediaDevices,
    });

    window.HTMLMediaElement.prototype.play = vi.fn().mockResolvedValue(undefined);

    HTMLCanvasElement.prototype.getContext = vi.fn().mockReturnValue({
      drawImage: vi.fn(),
    });

    HTMLCanvasElement.prototype.toBlob = vi.fn(function (
      this: HTMLCanvasElement,
      callback: (blob: Blob | null) => void,
      type?: string
    ) {
      const blob = new Blob(['mock-photo-bytes'], { type: type || 'image/jpeg' });
      callback(blob);
    });

    globalThis.URL.createObjectURL = vi.fn(() => 'blob:http://localhost/mock-photo');
    globalThis.URL.revokeObjectURL = vi.fn();
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    if (originalMediaDevices) {
      Object.defineProperty(navigator, 'mediaDevices', {
        writable: true,
        configurable: true,
        value: originalMediaDevices,
      });
    }
  });

  it('renders fieldset legend and empty state', () => {
    render(<PhotoCapture label="Intake photos" photos={[]} onChange={vi.fn()} disabled={false} />, { wrapper });

    expect(screen.getByText('Intake photos')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Take photo' })).toBeEnabled();
    expect(screen.getByLabelText('Choose or capture photos')).toBeInTheDocument();
  });

  it('handles standard file input selection and invalid file errors', () => {
    const onChange = vi.fn();
    render(<PhotoCapture label="Intake photos" photos={[]} onChange={onChange} disabled={false} />, { wrapper });

    const fileInput = screen.getByLabelText('Choose or capture photos');

    // Valid file upload
    const validFile = new File(['valid'], 'sample.jpg', { type: 'image/jpeg' });
    fireEvent.change(fileInput, { target: { files: [validFile] } });

    expect(onChange).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledWith([
      expect.objectContaining({
        id: expect.any(String),
        file: validFile,
      }),
    ]);

    // Invalid file type error
    const invalidFile = new File(['invalid'], 'document.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [invalidFile] } });

    expect(screen.getByText('Choose JPEG or PNG images up to 5 MiB.')).toBeInTheDocument();
  });

  it('renders photo list and allows removing photos', () => {
    const onChange = vi.fn();
    const photos: Photo[] = [
      { id: 'p1', file: new File(['1'], 'front.jpg', { type: 'image/jpeg' }) },
      { id: 'p2', file: new File(['2'], 'side.png', { type: 'image/png' }) },
    ];

    render(<PhotoCapture label="Intake photos" photos={photos} onChange={onChange} disabled={false} />, { wrapper });

    expect(screen.getByText('front.jpg')).toBeInTheDocument();
    expect(screen.getByText('side.png')).toBeInTheDocument();

    const removeButtons = screen.getAllByRole('button', { name: 'Remove' });
    expect(removeButtons).toHaveLength(2);

    fireEvent.click(removeButtons[0]);
    expect(onChange).toHaveBeenCalledWith([photos[1]]);
  });

  it('disables controls when disabled prop is true', () => {
    render(<PhotoCapture label="Intake photos" photos={[]} onChange={vi.fn()} disabled={true} />, { wrapper });

    expect(screen.getByRole('button', { name: 'Take photo' })).toBeDisabled();
    expect(screen.getByLabelText('Choose or capture photos')).toBeDisabled();
  });

  it('opens camera modal, captures a frame, retakes, and confirms photo', async () => {
    const onChange = vi.fn();
    render(<PhotoCapture label="Intake photos" photos={[]} onChange={onChange} disabled={false} />, { wrapper });

    // Click Take photo button
    fireEvent.click(screen.getByRole('button', { name: 'Take photo' }));

    // Modal opens and getUserMedia is called
    await waitFor(() => {
      expect(navigator.mediaDevices.getUserMedia).toHaveBeenCalledWith({
        video: { facingMode: { ideal: 'environment' } },
        audio: false,
      });
    });

    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(screen.getByLabelText('Switch camera')).toBeInTheDocument();

    // Click Capture button
    const captureBtn = screen.getByRole('button', { name: 'Capture' });
    expect(captureBtn).toBeEnabled();
    fireEvent.click(captureBtn);

    // Track stopped upon capture to show still preview
    expect(mockTrack.stop).toHaveBeenCalled();

    // Still preview buttons appear
    const retakeBtn = await screen.findByRole('button', { name: 'Retake' });
    const usePhotoBtn = screen.getByRole('button', { name: 'Use photo' });
    expect(retakeBtn).toBeInTheDocument();
    expect(usePhotoBtn).toBeInTheDocument();

    // Test retake restarts camera
    fireEvent.click(retakeBtn);
    await waitFor(() => {
      expect(navigator.mediaDevices.getUserMedia).toHaveBeenCalledTimes(2);
    });

    // Capture again
    fireEvent.click(screen.getByRole('button', { name: 'Capture' }));

    // Confirm with "Use photo"
    fireEvent.click(await screen.findByRole('button', { name: 'Use photo' }));

    expect(onChange).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledWith([
      expect.objectContaining({
        id: expect.any(String),
        file: expect.objectContaining({
          type: 'image/jpeg',
          name: expect.stringMatching(/^camera_\d+\.jpg$/),
        }),
      }),
    ]);

    // Modal is closed
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });

  it('allows switching cameras when multiple video input devices are available', async () => {
    render(<PhotoCapture label="Intake photos" photos={[]} onChange={vi.fn()} disabled={false} />, { wrapper });

    fireEvent.click(screen.getByRole('button', { name: 'Take photo' }));

    const deviceSelect = await screen.findByLabelText('Switch camera');
    expect(deviceSelect).toBeInTheDocument();

    // Switch to second camera
    fireEvent.change(deviceSelect, { target: { value: 'cam-2' } });

    await waitFor(() => {
      expect(navigator.mediaDevices.getUserMedia).toHaveBeenCalledWith({
        video: { deviceId: { exact: 'cam-2' } },
        audio: false,
      });
    });
  });

  it('displays error alert and retry button when camera access fails', async () => {
    vi.mocked(navigator.mediaDevices.getUserMedia).mockRejectedValueOnce(new Error('Permission denied'));

    render(<PhotoCapture label="Intake photos" photos={[]} onChange={vi.fn()} disabled={false} />, { wrapper });

    fireEvent.click(screen.getByRole('button', { name: 'Take photo' }));

    expect(await screen.findByText('Camera is unavailable or permission was denied.')).toBeInTheDocument();

    const retryBtn = screen.getByRole('button', { name: 'Retry' });
    expect(retryBtn).toBeInTheDocument();

    // Retry successfully
    fireEvent.click(retryBtn);

    await waitFor(() => {
      expect(screen.queryByText('Camera is unavailable or permission was denied.')).not.toBeInTheDocument();
    });
  });

  it('stops media stream tracks when closing the modal or unmounting', async () => {
    const { unmount } = render(
      <PhotoCapture label="Intake photos" photos={[]} onChange={vi.fn()} disabled={false} />,
      { wrapper }
    );

    fireEvent.click(screen.getByRole('button', { name: 'Take photo' }));

    await waitFor(() => {
      expect(navigator.mediaDevices.getUserMedia).toHaveBeenCalled();
    });

    const cancelBtn = await screen.findByRole('button', { name: 'Cancel' });
    fireEvent.click(cancelBtn);

    expect(mockTrack.stop).toHaveBeenCalled();

    // Reopen and test unmount cleanup
    fireEvent.click(screen.getByRole('button', { name: 'Take photo' }));
    await screen.findByRole('button', { name: 'Cancel' });

    unmount();
    expect(mockTrack.stop).toHaveBeenCalled();
  });
});
