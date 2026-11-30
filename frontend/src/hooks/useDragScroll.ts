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
const FRICTION_PER_FRAME = 0.968;
const FRAME_MS = 16.67;

const DRAG_ACCEL_THRESHOLD = 0.12;
const DRAG_MAX_MULTIPLIER = 30;
const DRAG_FREE_PAGES = 1;
const DRAG_MULTIPLIER_PER_PAGE = 0.5;

const EDGE_MIN_BASE_SPEED = 0.15;
const EDGE_MAX_BASE_SPEED = 0.45;
const EDGE_MAX_SPEED = 60;
const EDGE_TARGET_TRAVERSE_MS = 10_000;
const EDGE_ACCEL_RAMP_MS = 5_500;

function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

function getMaxScroll(el: HTMLElement): number {
  return Math.max(0, el.scrollHeight - el.clientHeight);
}

function computeDragMultiplier(
  speedPxPerMs: number,
  maxScroll: number,
  clientHeight: number,
): number {
  if (speedPxPerMs <= DRAG_ACCEL_THRESHOLD || maxScroll <= 0) {
    return 1;
  }
  const pages = maxScroll / Math.max(clientHeight, 1);
  const adaptiveMaxMultiplier = Math.min(
    DRAG_MAX_MULTIPLIER,
    1 + Math.max(0, pages - DRAG_FREE_PAGES) * DRAG_MULTIPLIER_PER_PAGE,
  );
  const excess = speedPxPerMs - DRAG_ACCEL_THRESHOLD;
  return Math.min(adaptiveMaxMultiplier, 1 + Math.pow(excess, 1.35) * 5.0);
}

function computeEdgeSpeed(overshootPx: number, holdMs: number, maxScroll: number): number {
  if (maxScroll <= 0) {
    return 0;
  }
  const baseSpeed = Math.min(
    EDGE_MAX_BASE_SPEED,
    Math.max(EDGE_MIN_BASE_SPEED, maxScroll / 12_000),
  );
  const effectiveFullSpeedWindowMs = EDGE_TARGET_TRAVERSE_MS - EDGE_ACCEL_RAMP_MS * 0.57;
  const targetTopSpeed = Math.min(
    EDGE_MAX_SPEED,
    Math.max(baseSpeed, maxScroll / effectiveFullSpeedWindowMs),
  );
  const rampProgress = Math.min(1, Math.max(0, holdMs) / EDGE_ACCEL_RAMP_MS);
  const easedRamp = Math.pow(rampProgress, 1.3);
  const overshootFactor = Math.min(1.25, Math.max(0.6, 0.6 + overshootPx / 120));
  return Math.min(
    EDGE_MAX_SPEED,
    (baseSpeed + (targetTopSpeed - baseSpeed) * easedRamp) * overshootFactor,
  );
}

export function useDragScroll(containerRef: RefObject<HTMLDivElement | null>) {
  const [isDragging, setIsDragging] = useState(false);

  const activePointerIdRef = useRef<number | null>(null);
  const startYRef = useRef(0);
  const lastYRef = useRef(0);
  const lastTimeRef = useRef(0);
  const pointerClientYRef = useRef(0);
  const scrollVelocityRef = useRef(0);
  const draggingRef = useRef(false);
  const suppressNextClickRef = useRef(false);
  const momentumFrameRef = useRef<number | null>(null);
  const edgeFrameRef = useRef<number | null>(null);

  const stopMomentum = useCallback(() => {
    if (momentumFrameRef.current !== null) {
      cancelAnimationFrame(momentumFrameRef.current);
      momentumFrameRef.current = null;
    }
    scrollVelocityRef.current = 0;
  }, []);

  const stopEdgeAutoScroll = useCallback(() => {
    if (edgeFrameRef.current !== null) {
      cancelAnimationFrame(edgeFrameRef.current);
      edgeFrameRef.current = null;
    }
  }, []);

  useEffect(() => {
    return () => {
      stopMomentum();
      stopEdgeAutoScroll();
    };
  }, [stopEdgeAutoScroll, stopMomentum]);

  const ensureEdgeAutoScroll = useCallback(() => {
    if (edgeFrameRef.current !== null) return;

    const holdStartTime = performance.now();
    let previousTime = holdStartTime;

    const step = (now: number) => {
      const target = containerRef.current;
      if (!draggingRef.current || !target) {
        edgeFrameRef.current = null;
        return;
      }

      const rect = target.getBoundingClientRect();
      const clientY = pointerClientYRef.current;
      const dt = Math.min(now - previousTime, 64);
      const holdMs = Math.max(0, now - holdStartTime);
      previousTime = now;

      const maxScroll = getMaxScroll(target);

      if (clientY < rect.top) {
        const overshoot = rect.top - clientY;
        const speed = computeEdgeSpeed(overshoot, holdMs, maxScroll);
        target.scrollTop += speed * dt;
        scrollVelocityRef.current = speed;
      } else if (clientY > rect.bottom) {
        const overshoot = clientY - rect.bottom;
        const speed = computeEdgeSpeed(overshoot, holdMs, maxScroll);
        target.scrollTop -= speed * dt;
        scrollVelocityRef.current = -speed;
      } else {
        edgeFrameRef.current = null;
        return;
      }

      edgeFrameRef.current = requestAnimationFrame(step);
    };

    edgeFrameRef.current = requestAnimationFrame(step);
  }, [containerRef]);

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
      stopEdgeAutoScroll();
      activePointerIdRef.current = e.pointerId;
      startYRef.current = e.clientY;
      lastYRef.current = e.clientY;
      pointerClientYRef.current = e.clientY;
      lastTimeRef.current = performance.now();
      scrollVelocityRef.current = 0;
      draggingRef.current = false;
      suppressNextClickRef.current = false;
    },
    [containerRef, stopEdgeAutoScroll, stopMomentum],
  );

  const onPointerMove = useCallback(
    (e: PointerEvent<HTMLDivElement>) => {
      if (activePointerIdRef.current !== e.pointerId) return;
      const el = containerRef.current;
      if (!el) return;

      pointerClientYRef.current = e.clientY;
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

      const rect = el.getBoundingClientRect();
      const outsideEdge = rect.height > 0 && (e.clientY < rect.top || e.clientY > rect.bottom);
      if (outsideEdge) {
        ensureEdgeAutoScroll();
      } else {
        stopEdgeAutoScroll();
      }

      const now = performance.now();
      const dt = Math.max(now - lastTimeRef.current, 1);
      const stepDeltaY = e.clientY - lastYRef.current;
      const pointerSpeed = Math.abs(stepDeltaY) / dt;
      const multiplier = computeDragMultiplier(pointerSpeed, getMaxScroll(el), el.clientHeight);
      const scrollStep = -stepDeltaY * multiplier;

      if (!outsideEdge && stepDeltaY !== 0) {
        const instantScrollVelocity = scrollStep / dt;
        scrollVelocityRef.current = scrollVelocityRef.current * 0.35 + instantScrollVelocity * 0.65;
        el.scrollTop += scrollStep;
      }

      lastYRef.current = e.clientY;
      lastTimeRef.current = now;
    },
    [containerRef, ensureEdgeAutoScroll, stopEdgeAutoScroll],
  );

  const finishDrag = useCallback(
    (e: PointerEvent<HTMLDivElement>) => {
      if (activePointerIdRef.current !== e.pointerId) return;
      const el = containerRef.current;
      const wasDragging = draggingRef.current;
      const wasEdgeScrolling = edgeFrameRef.current !== null;

      activePointerIdRef.current = null;
      draggingRef.current = false;
      setIsDragging(false);
      stopEdgeAutoScroll();

      if (el && typeof el.releasePointerCapture === 'function') {
        try {
          if (typeof el.hasPointerCapture !== 'function' || el.hasPointerCapture(e.pointerId)) {
            el.releasePointerCapture(e.pointerId);
          }
        } catch {
          // Ignore if capture was already released
        }
      }

      if (wasDragging && !wasEdgeScrolling) {
        const elapsedSinceMove = performance.now() - lastTimeRef.current;
        if (elapsedSinceMove < 80) {
          startMomentum();
        } else {
          scrollVelocityRef.current = 0;
        }
      } else {
        scrollVelocityRef.current = 0;
      }
    },
    [containerRef, startMomentum, stopEdgeAutoScroll],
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
