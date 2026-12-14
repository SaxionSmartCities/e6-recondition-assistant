import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useDebouncedSearch } from './useDebouncedSearch';

describe('useDebouncedSearch', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('initializes with default values', () => {
    const { result } = renderHook(() => useDebouncedSearch(''));

    expect(result.current.input).toBe('');
    expect(result.current.debouncedValue).toBe('');
    expect(result.current.effectiveSearch).toBe('');
  });

  it('initializes with non-empty initial value', () => {
    const { result } = renderHook(() => useDebouncedSearch('vacuum'));

    expect(result.current.input).toBe('vacuum');
    expect(result.current.debouncedValue).toBe('vacuum');
    expect(result.current.effectiveSearch).toBe('vacuum');
  });

  it('does not trigger onSearchChange or set effectiveSearch when input is below minChars', () => {
    const onSearchChange = vi.fn();
    const { result } = renderHook(() =>
      useDebouncedSearch('', { delay: 250, minChars: 2, onSearchChange }),
    );

    act(() => {
      result.current.handleChange('a');
    });

    expect(result.current.input).toBe('a');
    expect(result.current.effectiveSearch).toBe('');

    act(() => {
      vi.advanceTimersByTime(250);
    });

    expect(result.current.debouncedValue).toBe('a');
    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).not.toHaveBeenCalled();
  });

  it('triggers onSearchChange and updates effectiveSearch after delay when input meets minChars', () => {
    const onSearchChange = vi.fn();
    const { result } = renderHook(() =>
      useDebouncedSearch('', { delay: 250, minChars: 2, onSearchChange }),
    );

    act(() => {
      result.current.handleChange('ab');
    });

    expect(result.current.input).toBe('ab');
    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).not.toHaveBeenCalled();

    act(() => {
      vi.advanceTimersByTime(249);
    });

    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).not.toHaveBeenCalled();

    act(() => {
      vi.advanceTimersByTime(1);
    });

    expect(result.current.debouncedValue).toBe('ab');
    expect(result.current.effectiveSearch).toBe('ab');
    expect(onSearchChange).toHaveBeenCalledWith('ab');
  });

  it('resets timer on rapid typing', () => {
    const onSearchChange = vi.fn();
    const { result } = renderHook(() =>
      useDebouncedSearch('', { delay: 250, minChars: 2, onSearchChange }),
    );

    act(() => {
      result.current.handleChange('ab');
    });

    act(() => {
      vi.advanceTimersByTime(150);
    });

    act(() => {
      result.current.handleChange('abc');
    });

    act(() => {
      vi.advanceTimersByTime(150);
    });

    // 300ms total elapsed, but only 150ms since last change
    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).not.toHaveBeenCalled();

    act(() => {
      vi.advanceTimersByTime(100);
    });

    expect(result.current.debouncedValue).toBe('abc');
    expect(result.current.effectiveSearch).toBe('abc');
    expect(onSearchChange).toHaveBeenCalledTimes(1);
    expect(onSearchChange).toHaveBeenCalledWith('abc');
  });

  it('immediately resets when input is cleared to empty', () => {
    const onSearchChange = vi.fn();
    const { result } = renderHook(() =>
      useDebouncedSearch('vacuum', { delay: 250, minChars: 2, onSearchChange }),
    );

    expect(result.current.effectiveSearch).toBe('vacuum');

    act(() => {
      result.current.handleChange('');
    });

    expect(result.current.input).toBe('');
    expect(result.current.debouncedValue).toBe('');
    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).toHaveBeenCalledWith(null);
  });

  it('clears active search when user reduces input to 1 character', () => {
    const onSearchChange = vi.fn();
    const { result } = renderHook(() =>
      useDebouncedSearch('vacuum', { delay: 250, minChars: 2, onSearchChange }),
    );

    act(() => {
      result.current.handleChange('v');
    });

    expect(result.current.input).toBe('v');

    act(() => {
      vi.advanceTimersByTime(250);
    });

    expect(result.current.debouncedValue).toBe('v');
    expect(result.current.effectiveSearch).toBe('');
    expect(onSearchChange).toHaveBeenCalledWith(null);
  });

  it('syncs input when external initialValue changes', () => {
    let urlSearch = 'initial';
    const { result, rerender } = renderHook(() =>
      useDebouncedSearch(urlSearch, { delay: 250, minChars: 2 }),
    );

    expect(result.current.input).toBe('initial');

    urlSearch = 'updated';
    rerender();

    expect(result.current.input).toBe('updated');
    expect(result.current.debouncedValue).toBe('updated');
    expect(result.current.effectiveSearch).toBe('updated');
  });
});
