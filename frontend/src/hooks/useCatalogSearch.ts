import { useCallback, useEffect, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type { CatalogSearchItemResponse } from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';

interface UseCatalogSearchOptions {
  limit?: number;
  debounceMs?: number;
  apiClient?: ApiClient;
}

export function useCatalogSearch({
  limit = 12,
  debounceMs = 300,
  apiClient = api,
}: UseCatalogSearchOptions = {}) {
  const [query, setQuery] = useState('');
  const [items, setItems] = useState<CatalogSearchItemResponse[]>([]);
  const [tmdbIncluded, setTmdbIncluded] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    const trimmed = query.trim();
    if (abortRef.current) {
      abortRef.current.abort();
      abortRef.current = null;
    }

    if (trimmed.length < 2) {
      setItems([]);
      setLoading(false);
      setError(null);
      return;
    }

    setLoading(true);
    setError(null);
    const timer = window.setTimeout(() => {
      const controller = new AbortController();
      abortRef.current = controller;
      void apiClient
        .searchCatalog(trimmed, limit, controller.signal)
        .then((res) => {
          if (controller.signal.aborted) return;
          setItems(res.items);
          setTmdbIncluded(res.tmdbIncluded);
          setLoading(false);
        })
        .catch((err: unknown) => {
          if (isAbortError(err) || controller.signal.aborted) return;
          setError(getErrorMessage(err));
          setLoading(false);
        });
    }, debounceMs);

    return () => {
      window.clearTimeout(timer);
      if (abortRef.current) {
        abortRef.current.abort();
        abortRef.current = null;
      }
    };
  }, [apiClient, debounceMs, limit, query]);

  const clear = useCallback(() => {
    setQuery('');
    setItems([]);
    setError(null);
    setLoading(false);
  }, []);

  return {
    query,
    setQuery,
    items,
    tmdbIncluded,
    loading,
    error,
    clear,
  };
}
