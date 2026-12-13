import { useCallback, useEffect, useRef, useState, type RefObject } from 'react';

interface UseScrollCueOptions {
  containerRef: RefObject<HTMLElement | null>;
  minOverflowPx?: number;
  bottomThresholdPx?: number;
  nearEndThresholdPx?: number;
  onNearEnd?: () => void;
  observeResize?: boolean;
}

export function useScrollCue({
  containerRef,
  minOverflowPx = 8,
  bottomThresholdPx = 8,
  nearEndThresholdPx,
  onNearEnd,
  observeResize = true,
}: UseScrollCueOptions) {
  const [canScrollDown, setCanScrollDown] = useState(false);
  const [atBottom, setAtBottom] = useState(true);
  const rafRef = useRef<number | null>(null);
  const onNearEndRef = useRef(onNearEnd);

  useEffect(() => {
    onNearEndRef.current = onNearEnd;
  }, [onNearEnd]);

  const updateScrollCue = useCallback(() => {
    const el = containerRef.current;
    if (!el) return;
    const distanceToBottom = el.scrollHeight - el.scrollTop - el.clientHeight;
    const hasOverflow = el.scrollHeight > el.clientHeight + minOverflowPx;
    const isNearBottom = distanceToBottom <= bottomThresholdPx;
    const nextCanScroll = hasOverflow && !isNearBottom;
    setAtBottom((prev) => (prev === isNearBottom ? prev : isNearBottom));
    setCanScrollDown((prev) => (prev === nextCanScroll ? prev : nextCanScroll));
    if (nearEndThresholdPx !== undefined && distanceToBottom < nearEndThresholdPx) {
      onNearEndRef.current?.();
    }
  }, [bottomThresholdPx, containerRef, minOverflowPx, nearEndThresholdPx]);

  const scheduleScrollCueUpdate = useCallback(() => {
    if (rafRef.current !== null) return;
    rafRef.current = requestAnimationFrame(() => {
      rafRef.current = null;
      updateScrollCue();
    });
  }, [updateScrollCue]);

  useEffect(() => {
    return () => {
      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    if (!observeResize) return;
    const el = containerRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(() => {
      updateScrollCue();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [containerRef, observeResize, updateScrollCue]);

  return {
    canScrollDown,
    atBottom,
    updateScrollCue,
    scheduleScrollCueUpdate,
  };
}
