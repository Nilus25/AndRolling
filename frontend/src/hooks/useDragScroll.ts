import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type DragEvent,
  type MouseEvent,
  type PointerEvent,
  type RefObject,
} from 'react';

const DRAG_THRESHOLD_PX = 5;
const MIN_FLING_VELOCITY = 0.08;
const STOP_VELOCITY = 0.025;
const FRICTION_PER_FRAME = 0.955;
const FRAME_MS = 16.67;

const DRAG_ACCEL_THRESHOLD = 0.35;
const DRAG_MAX_MULTIPLIER = 5.5;

const WHEEL_BURST_WINDOW_MS = 220;
const WHEEL_ACCEL_STEP = 0.65;
const WHEEL_MAX_MULTIPLIER = 7;

function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

function computeDragMultiplier(speedPxPerMs: number): number {
  if (speedPxPerMs <= DRAG_ACCEL_THRESHOLD) {
    return 1;
  }
  const excess = speedPxPerMs - DRAG_ACCEL_THRESHOLD;
  return Math.min(DRAG_MAX_MULTIPLIER, 1 + Math.pow(excess, 1.25) * 2.4);
}

function normalizeWheelDelta(event: WheelEvent, containerHeight: number): number {
  if (event.deltaMode === 1) {
    return event.deltaY * 32;
  }
  if (event.deltaMode === 2) {
    return event.deltaY * containerHeight;
  }
  return event.deltaY;
}

export function useDragScroll(
  containerRef: RefObject<HTMLDivElement | null>,
  attached = true,
) {
  const [isDragging, setIsDragging] = useState(false);

  const activePointerIdRef = useRef<number | null>(null);
  const startYRef = useRef(0);
  const lastYRef = useRef(0);
  const lastTimeRef = useRef(0);
  const scrollVelocityRef = useRef(0);
  const draggingRef = useRef(false);
  const suppressNextClickRef = useRef(false);
  const momentumFrameRef = useRef<number | null>(null);

  const lastWheelTimeRef = useRef(0);
  const lastWheelDirRef = useRef(0);
  const wheelMultiplierRef = useRef(1);

  const stopMomentum = useCallback(() => {
    if (momentumFrameRef.current !== null) {
      cancelAnimationFrame(momentumFrameRef.current);
      momentumFrameRef.current = null;
    }
    scrollVelocityRef.current = 0;
  }, []);

  useEffect(() => {
    return () => {
      stopMomentum();
    };
  }, [stopMomentum]);

  useEffect(() => {
    if (!attached) return;
    const el = containerRef.current;
    if (!el) return;

    const handleWheel = (event: WheelEvent) => {
      if (event.ctrlKey || event.deltaY === 0) return;

      stopMomentum();
      const rawDelta = normalizeWheelDelta(event, el.clientHeight || 420);
      const direction = Math.sign(rawDelta);
      const now = performance.now();
      const elapsed = now - lastWheelTimeRef.current;

      if (direction === lastWheelDirRef.current && elapsed < WHEEL_BURST_WINDOW_MS) {
        wheelMultiplierRef.current = Math.min(
          WHEEL_MAX_MULTIPLIER,
          wheelMultiplierRef.current + WHEEL_ACCEL_STEP,
        );
      } else {
        wheelMultiplierRef.current = 1;
      }

      lastWheelTimeRef.current = now;
      lastWheelDirRef.current = direction;

      const boostedDelta = rawDelta * wheelMultiplierRef.current;
      const before = el.scrollTop;
      el.scrollTop = before + boostedDelta;

      if (el.scrollTop !== before) {
        event.preventDefault();
      }
    };

    el.addEventListener('wheel', handleWheel, { passive: false });
    return () => {
      el.removeEventListener('wheel', handleWheel);
    };
  }, [attached, containerRef, stopMomentum]);

  const startMomentum = useCallback(() => {
    if (prefersReducedMotion()) {
      scrollVelocityRef.current = 0;
      return;
    }
    const el = containerRef.current;
    if (!el || Math.abs(scrollVelocityRef.current) < MIN_FLING_VELOCITY) {
      scrollVelocityRef.current = 0;
      return;
    }

    let previousTime = performance.now();

    const step = (now: number) => {
      const target = containerRef.current;
      if (!target) {
        momentumFrameRef.current = null;
        return;
      }

      const dt = Math.min(now - previousTime, 64);
      previousTime = now;

      const before = target.scrollTop;
      target.scrollTop = before + scrollVelocityRef.current * dt;
      scrollVelocityRef.current *= Math.pow(FRICTION_PER_FRAME, dt / FRAME_MS);

      const hitBoundary =
        Math.abs(target.scrollTop - before) < 0.1 && Math.abs(scrollVelocityRef.current * dt) >= 0.5;
      if (Math.abs(scrollVelocityRef.current) < STOP_VELOCITY || hitBoundary) {
        scrollVelocityRef.current = 0;
        momentumFrameRef.current = null;
        return;
      }

      momentumFrameRef.current = requestAnimationFrame(step);
    };

    momentumFrameRef.current = requestAnimationFrame(step);
  }, [containerRef]);

  const onPointerDown = useCallback(
    (e: PointerEvent<HTMLDivElement>) => {
      if (e.pointerType !== 'mouse' || e.button !== 0) return;
      const el = containerRef.current;
      if (!el) return;

      stopMomentum();
      activePointerIdRef.current = e.pointerId;
      startYRef.current = e.clientY;
      lastYRef.current = e.clientY;
      lastTimeRef.current = performance.now();
      scrollVelocityRef.current = 0;
      draggingRef.current = false;
      suppressNextClickRef.current = false;
    },
    [containerRef, stopMomentum],
  );

  const onPointerMove = useCallback(
    (e: PointerEvent<HTMLDivElement>) => {
      if (activePointerIdRef.current !== e.pointerId) return;
      const el = containerRef.current;
      if (!el) return;

      const deltaFromStart = e.clientY - startYRef.current;
      if (!draggingRef.current) {
        if (Math.abs(deltaFromStart) < DRAG_THRESHOLD_PX) return;
        draggingRef.current = true;
        suppressNextClickRef.current = true;
        setIsDragging(true);
        if (typeof el.setPointerCapture === 'function') {
          try {
            el.setPointerCapture(e.pointerId);
          } catch {
            // Pointer capture may fail in synthetic test environments
          }
        }
        window.getSelection()?.removeAllRanges();
      }

      const now = performance.now();
      const dt = Math.max(now - lastTimeRef.current, 1);
      const stepDeltaY = e.clientY - lastYRef.current;
      const pointerSpeed = Math.abs(stepDeltaY) / dt;
      const multiplier = computeDragMultiplier(pointerSpeed);
      const scrollStep = -stepDeltaY * multiplier;

      const instantScrollVelocity = scrollStep / dt;
      scrollVelocityRef.current = scrollVelocityRef.current * 0.35 + instantScrollVelocity * 0.65;

      lastYRef.current = e.clientY;
      lastTimeRef.current = now;

      el.scrollTop += scrollStep;
    },
    [containerRef],
  );

  const finishDrag = useCallback(
    (e: PointerEvent<HTMLDivElement>) => {
      if (activePointerIdRef.current !== e.pointerId) return;
      const el = containerRef.current;
      const wasDragging = draggingRef.current;

      activePointerIdRef.current = null;
      draggingRef.current = false;
      setIsDragging(false);

      if (el && typeof el.releasePointerCapture === 'function') {
        try {
          if (typeof el.hasPointerCapture !== 'function' || el.hasPointerCapture(e.pointerId)) {
            el.releasePointerCapture(e.pointerId);
          }
        } catch {
          // Ignore if capture was already released
        }
      }

      if (wasDragging) {
        const elapsedSinceMove = performance.now() - lastTimeRef.current;
        if (elapsedSinceMove < 80) {
          startMomentum();
        } else {
          scrollVelocityRef.current = 0;
        }
      }
    },
    [containerRef, startMomentum],
  );

  const onClickCapture = useCallback((e: MouseEvent<HTMLDivElement>) => {
    if (suppressNextClickRef.current) {
      e.preventDefault();
      e.stopPropagation();
      suppressNextClickRef.current = false;
    }
  }, []);

  const onDragStart = useCallback((e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
  }, []);

  return {
    isDragging,
    dragHandlers: {
      onPointerDown,
      onPointerMove,
      onPointerUp: finishDrag,
      onPointerCancel: finishDrag,
      onClickCapture,
      onDragStart,
    },
  };
}
