import { useCallback, useRef } from 'react';
import type { TouchEvent } from 'react';

interface UseSwipeTabsOptions {
  onSwipeLeft: () => void;
  onSwipeRight: () => void;
  disabled?: boolean;
  thresholdPx?: number;
}

interface TouchPoint {
  x: number;
  y: number;
  time: number;
}

const DEFAULT_THRESHOLD_PX = 48;
const MAX_SWIPE_DURATION_MS = 1200;
const HORIZONTAL_DOMINANCE_RATIO = 1.35;

function isSwipeIgnoredTarget(target: EventTarget | null, boundary: HTMLElement | null): boolean {
  if (!(target instanceof Element)) return false;
  if (target.closest('input, textarea, select, [role="slider"], [data-no-swipe]') !== null) {
    return true;
  }

  const dialog = target.closest('[role="dialog"][aria-modal="true"]');
  if (dialog && (!boundary || !dialog.contains(boundary))) {
    return true;
  }

  let current: Element | null = target;
  while (current && current !== boundary) {
    if (current instanceof HTMLElement && current.scrollWidth > current.clientWidth + 1) {
      const overflowX = window.getComputedStyle(current).overflowX;
      if (overflowX === 'auto' || overflowX === 'scroll') {
        return true;
      }
    }
    current = current.parentElement;
  }
  return false;
}

export function useSwipeTabs({
  onSwipeLeft,
  onSwipeRight,
  disabled = false,
  thresholdPx = DEFAULT_THRESHOLD_PX,
}: UseSwipeTabsOptions) {
  const startRef = useRef<TouchPoint | null>(null);
  const lastRef = useRef<{ x: number; y: number } | null>(null);

  const onTouchStart = useCallback(
    (event: TouchEvent<HTMLElement>) => {
      if (disabled || event.touches.length !== 1) {
        startRef.current = null;
        lastRef.current = null;
        return;
      }
      if (isSwipeIgnoredTarget(event.target, event.currentTarget)) {
        startRef.current = null;
        lastRef.current = null;
        return;
      }
      const touch = event.touches[0];
      startRef.current = { x: touch.clientX, y: touch.clientY, time: Date.now() };
      lastRef.current = { x: touch.clientX, y: touch.clientY };
    },
    [disabled],
  );

  const onTouchMove = useCallback(
    (event: TouchEvent<HTMLElement>) => {
      if (!startRef.current || disabled || event.touches.length !== 1) {
        return;
      }
      const touch = event.touches[0];
      lastRef.current = { x: touch.clientX, y: touch.clientY };
    },
    [disabled],
  );

  const onTouchEnd = useCallback(
    (event: TouchEvent<HTMLElement>) => {
      const start = startRef.current;
      const last = lastRef.current;
      startRef.current = null;
      lastRef.current = null;
      if (!start || disabled) {
        return;
      }

      const touch = event.changedTouches[0];
      const endX = touch ? touch.clientX : last?.x;
      const endY = touch ? touch.clientY : last?.y;
      if (endX === undefined || endY === undefined) {
        return;
      }

      const dx = endX - start.x;
      const dy = endY - start.y;
      const elapsed = Date.now() - start.time;

      if (elapsed > MAX_SWIPE_DURATION_MS) return;
      if (Math.abs(dx) < thresholdPx) return;
      if (Math.abs(dx) <= Math.abs(dy) * HORIZONTAL_DOMINANCE_RATIO) return;

      if (dx < 0) {
        onSwipeLeft();
      } else {
        onSwipeRight();
      }
    },
    [disabled, onSwipeLeft, onSwipeRight, thresholdPx],
  );

  const onTouchCancel = useCallback(() => {
    startRef.current = null;
    lastRef.current = null;
  }, []);

  return {
    swipeHandlers: {
      onTouchStart,
      onTouchMove,
      onTouchEnd,
      onTouchCancel,
    },
  };
}
