import { useEffect, useMemo, useRef, useState } from 'react';

export interface UseDebouncedSearchOptions {
  delay?: number;
  minChars?: number;
  onSearchChange?: (value: string | null) => void;
}

export function useDebouncedSearch(
  initialValue: string = '',
  options: UseDebouncedSearchOptions = {},
) {
  const { delay = 250, minChars = 2, onSearchChange } = options;

  const [input, setInput] = useState(initialValue);
  const [debouncedValue, setDebouncedValue] = useState(initialValue);
  const [prevInitialValue, setPrevInitialValue] = useState(initialValue);

  if (prevInitialValue !== initialValue) {
    setPrevInitialValue(initialValue);
    if (input.trim() !== initialValue.trim()) {
      setInput(initialValue);
      setDebouncedValue(initialValue);
    }
  }

  const onSearchChangeRef = useRef(onSearchChange);
  useEffect(() => {
    onSearchChangeRef.current = onSearchChange;
  }, [onSearchChange]);

  // Debounce the input value with delay
  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedValue(input);
    }, delay);

    return () => clearTimeout(timer);
  }, [input, delay]);

  // Notify onSearchChange when debounced value changes
  useEffect(() => {
    if (!onSearchChangeRef.current) return;

    const trimmed = debouncedValue.trim();
    if (trimmed.length === 0) {
      if (initialValue !== '') {
        onSearchChangeRef.current(null);
      }
    } else if (trimmed.length >= minChars) {
      if (initialValue !== trimmed) {
        onSearchChangeRef.current(trimmed);
      }
    } else if (initialValue !== '') {
      onSearchChangeRef.current(null);
    }
  }, [debouncedValue, initialValue, minChars]);

  const effectiveSearch = useMemo(() => {
    const trimmed = debouncedValue.trim();
    return trimmed.length >= minChars ? trimmed : '';
  }, [debouncedValue, minChars]);

  const handleChange = (value: string) => {
    setInput(value);
    if (value.trim() === '') {
      setDebouncedValue('');
      if (initialValue !== '' && onSearchChangeRef.current) {
        onSearchChangeRef.current(null);
      }
    }
  };

  return {
    input,
    setInput,
    debouncedValue,
    effectiveSearch,
    handleChange,
  };
}
