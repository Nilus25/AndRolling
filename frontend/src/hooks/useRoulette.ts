import { useCallback, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type { FilterState, MediaItemResponse } from '../types/api';
import { SPIN_HISTORY_LIMIT } from '../utils/constants';
import { ApiError, getErrorMessage } from '../utils/errors';

export interface SpinHistoryEntry {
  item: MediaItemResponse;
  colorIndex: number;
}

async function fireRainbowConfetti(): Promise<void> {
  if (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    return;
  }
  const { default: confetti } = await import('canvas-confetti');
  confetti({
    particleCount: 75,
    spread: 85,
    origin: { y: 0.6 },
    colors: ['#FF1E56', '#FF7A00', '#FFE600', '#39FF14', '#00E5FF', '#9D4EDD', '#FF1E8A'],
  });
}

interface UseRouletteOptions {
  selectedWatchlistId: string | null;
  filter: FilterState;
  onError: (msg: string | null) => void;
  onUnauthorized: () => void;
  onAfterSpinComplete: () => void;
  apiClient?: ApiClient;
}

export function useRoulette({
  selectedWatchlistId,
  filter,
  onError,
  onUnauthorized,
  onAfterSpinComplete,
  apiClient = api,
}: UseRouletteOptions) {
  const [picking, setPicking] = useState(false);
  const [reelSpinning, setReelSpinning] = useState(false);
  const [reelSpinKey, setReelSpinKey] = useState(0);
  const [reelWinner, setReelWinner] = useState<MediaItemResponse | null>(null);
  const [reelCandidates, setReelCandidates] = useState<MediaItemResponse[]>([]);
  const [picked, setPicked] = useState<MediaItemResponse | null>(null);
  const [spinHistory, setSpinHistory] = useState<SpinHistoryEntry[]>([]);
  const nextColorIndexRef = useRef(0);

  const spin = useCallback(async () => {
    if (!selectedWatchlistId) return;
    onError(null);
    setPicking(true);
    try {
      const result = await apiClient.selectRandom(selectedWatchlistId, filter);
      setReelCandidates(result.reelCandidates);
      setReelWinner(result.picked);
      setReelSpinKey((k) => k + 1);
      setReelSpinning(true);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.status === 401) {
        onUnauthorized();
        return;
      }
      onError(getErrorMessage(err));
    } finally {
      setPicking(false);
    }
  }, [apiClient, filter, onError, onUnauthorized, selectedWatchlistId]);

  const handleSpinComplete = useCallback(() => {
    setReelSpinning(false);
    if (reelWinner) {
      setPicked(reelWinner);
      onAfterSpinComplete();
      setSpinHistory((prev) => {
        const existing = prev.find((entry) => entry.item.imdbId === reelWinner.imdbId);
        const colorIndex = existing
          ? existing.colorIndex
          : nextColorIndexRef.current++ % SPIN_HISTORY_LIMIT;
        const filtered = prev.filter((entry) => entry.item.imdbId !== reelWinner.imdbId);
        return [{ item: reelWinner, colorIndex }, ...filtered].slice(0, SPIN_HISTORY_LIMIT);
      });
      void fireRainbowConfetti();
    }
  }, [onAfterSpinComplete, reelWinner]);

  const selectFromHistory = useCallback((item: MediaItemResponse) => {
    setReelSpinning(false);
    setPicked(item);
  }, []);

  const resetRoulette = useCallback(() => {
    setPicked(null);
    setSpinHistory([]);
    setReelWinner(null);
    setReelCandidates([]);
    setReelSpinning(false);
  }, []);

  return {
    picking,
    reelSpinning,
    reelSpinKey,
    reelWinner,
    reelCandidates,
    picked,
    setPicked,
    spinHistory,
    spin,
    handleSpinComplete,
    selectFromHistory,
    resetRoulette,
  };
}
