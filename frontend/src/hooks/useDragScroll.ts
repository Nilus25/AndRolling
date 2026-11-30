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
const STOP_VELOCITY = 0.02;
const FRICTION_PER_FRAME = 0.94;
const FRAME_MS = 16.67;

function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

export function useDragScroll(containerRef: RefObject<HTMLDivElement | null>) {
  const [isDragging, setIsDragging] = useState(false);

  const activePointerIdRef = useRef<number | null>(null);
  const startYRef = useRef(0);
  const startScrollTopRef = useRef(0);
  const lastYRef = useRef(0);
  const lastTimeRef = useRef(0);
  const velocityRef = useRef(0);
  const draggingRef = useRef(false);
  const suppressNextClickRef = useRef(false);
  const momentumFrameRef = useRef<number | null>(null);

  const stopMomentum = useCallback(() => {
    if (momentumFrameRef.current !== null) {
      cancelAnimationFrame(momentumFrameRef.current);
      momentumFrameRef.current = null;
    }
    velocityRef.current = 0;
  }, []);

  useEffect(() => {
    return () => {
      stopMomentum();
    };
  }, [stopMomentum]);

  const startMomentum = useCallback(() => {
    if (prefersReducedMotion()) {
      velocityRef.current = 0;
      return;
    }
    const el = containerRef.current;
    if (!el || Math.abs(velocityRef.current) < MIN_FLING_VELOCITY) {
      velocityRef.current = 0;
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
      target.scrollTop = before - velocityRef.current * dt;
      velocityRef.current *= Math.pow(FRICTION_PER_FRAME, dt / FRAME_MS);

      const hitBoundary = Math.abs(target.scrollTop - before) < 0.1 && Math.abs(velocityRef.current * dt) >= 0.5;
      if (Math.abs(velocityRef.current) < STOP_VELOCITY || hitBoundary) {
        velocityRef.current = 0;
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
      startScrollTopRef.current = el.scrollTop;
      lastYRef.current = e.clientY;
      lastTimeRef.current = performance.now();
      velocityRef.current = 0;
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
      const dt = now - lastTimeRef.current;
      const stepDeltaY = e.clientY - lastYRef.current;
      if (dt > 0) {
        const instantVelocity = stepDeltaY / dt;
        velocityRef.current = velocityRef.current * 0.4 + instantVelocity * 0.6;
      }
      lastYRef.current = e.clientY;
      lastTimeRef.current = now;

      el.scrollTop = startScrollTopRef.current - deltaFromStart;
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
          velocityRef.current = 0;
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

  const onWheel = useCallback(() => {
    stopMomentum();
  }, [stopMomentum]);

  return {
    isDragging,
    dragHandlers: {
      onPointerDown,
      onPointerMove,
      onPointerUp: finishDrag,
      onPointerCancel: finishDrag,
      onClickCapture,
      onDragStart,
      onWheel,
    },
  };
}
