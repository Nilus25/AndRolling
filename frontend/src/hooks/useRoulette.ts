import { useCallback, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import { telemetry } from '../telemetry';
import type { FilterState, MatchedStreamingOfferResponse, MediaItemResponse } from '../types/api';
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
  isGuest?: boolean;
  onError: (msg: string | null) => void;
  onUnauthorized: () => void;
  onAfterSpinComplete: () => void;
  apiClient?: ApiClient;
}

export function useRoulette({
  selectedWatchlistId,
  filter,
  isGuest = false,
  onError,
  onUnauthorized,
  onAfterSpinComplete,
  apiClient = api,
}: UseRouletteOptions) {
  const [picking, setPicking] = useState(false);
  const [reelSpinning, setReelSpinning] = useState(false);
  const [reelSpinKey, setReelSpinKey] = useState(0);
  const [reelWinner, setReelWinner] = useState<MediaItemResponse | null>(null);
  const [reelWinnerOffers, setReelWinnerOffers] = useState<MatchedStreamingOfferResponse[]>([]);
  const [reelCandidates, setReelCandidates] = useState<MediaItemResponse[]>([]);
  const [picked, setPicked] = useState<MediaItemResponse | null>(null);
  const [pickedMatchedOffers, setPickedMatchedOffers] = useState<MatchedStreamingOfferResponse[]>([]);
  const [spinHistory, setSpinHistory] = useState<SpinHistoryEntry[]>([]);
  const nextColorIndexRef = useRef(0);

  const spin = useCallback(async () => {
    if (!selectedWatchlistId) return;
    onError(null);
    setPicking(true);
    telemetry.trackEvent('spin_started', {
      mode: isGuest ? 'guest' : 'auth',
      unseenOnly: String(filter.excludeSeen),
    });
    try {
      const result = await apiClient.selectRandom(selectedWatchlistId, filter);
      setReelCandidates(result.reelCandidates);
      setReelWinner(result.picked);
      setReelWinnerOffers(result.matchedOffers ?? []);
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
  }, [apiClient, filter, isGuest, onError, onUnauthorized, selectedWatchlistId]);

  const handleSpinComplete = useCallback(() => {
    setReelSpinning(false);
    if (reelWinner) {
      setPicked(reelWinner);
      setPickedMatchedOffers(reelWinnerOffers);
      telemetry.trackEvent('spin_completed', {
        mode: isGuest ? 'guest' : 'auth',
      });
      onAfterSpinComplete();
      setSpinHistory((prev) => {
        const existing = prev.find((entry) => entry.item.id === reelWinner.id);
        const colorIndex = existing
          ? existing.colorIndex
          : nextColorIndexRef.current++ % SPIN_HISTORY_LIMIT;
        const filtered = prev.filter((entry) => entry.item.id !== reelWinner.id);
        return [{ item: reelWinner, colorIndex }, ...filtered].slice(0, SPIN_HISTORY_LIMIT);
      });
      void fireRainbowConfetti();
    }
  }, [isGuest, onAfterSpinComplete, reelWinner, reelWinnerOffers]);

  const selectFromHistory = useCallback((item: MediaItemResponse) => {
    setReelSpinning(false);
    setPicked(item);
    setPickedMatchedOffers([]);
  }, []);

  const resetRoulette = useCallback(() => {
    setPicked(null);
    setPickedMatchedOffers([]);
    setSpinHistory([]);
    setReelWinner(null);
    setReelWinnerOffers([]);
    setReelCandidates([]);
    setReelSpinning(false);
  }, []);

  return useMemo(
    () => ({
      picking,
      reelSpinning,
      reelSpinKey,
      reelWinner,
      reelCandidates,
      picked,
      pickedMatchedOffers,
      setPicked,
      spinHistory,
      spin,
      handleSpinComplete,
      selectFromHistory,
      resetRoulette,
    }),
    [
      picking,
      reelSpinning,
      reelSpinKey,
      reelWinner,
      reelCandidates,
      picked,
      pickedMatchedOffers,
      spinHistory,
      spin,
      handleSpinComplete,
      selectFromHistory,
      resetRoulette,
    ],
  );
}
