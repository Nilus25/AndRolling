import { fireEvent, render, screen } from '@testing-library/react';
import { useRef } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useDragScroll } from '../useDragScroll';

function DragScrollHarness({ onItemClick }: { onItemClick: () => void }) {
  const ref = useRef<HTMLDivElement | null>(null);
  const { isDragging, dragHandlers } = useDragScroll(ref);
  return (
    <div
      ref={ref}
      data-testid="scroll-container"
      data-dragging={String(isDragging)}
      {...dragHandlers}
    >
      <button type="button" onClick={onItemClick}>
        Movie Row
      </button>
    </div>
  );
}

function mockScrollMetrics(el: HTMLElement, scrollHeight: number, clientHeight: number) {
  Object.defineProperty(el, 'scrollHeight', { value: scrollHeight, configurable: true });
  Object.defineProperty(el, 'clientHeight', { value: clientHeight, configurable: true });
}

describe('useDragScroll', () => {
  let nowMs = 0;

  beforeEach(() => {
    nowMs = 1000;
    vi.spyOn(performance, 'now').mockImplementation(() => nowMs);
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('allows normal clicks when pointer movement stays below threshold', () => {
    const onItemClick = vi.fn();
    render(<DragScrollHarness onItemClick={onItemClick} />);
    const container = screen.getByTestId('scroll-container');
    const button = screen.getByRole('button', { name: 'Movie Row' });

    fireEvent.pointerDown(container, { pointerId: 1, pointerType: 'mouse', button: 0, clientY: 100 });
    fireEvent.pointerMove(container, { pointerId: 1, pointerType: 'mouse', clientY: 98 });
    fireEvent.pointerUp(container, { pointerId: 1, pointerType: 'mouse', clientY: 98 });
    fireEvent.click(button);

    expect(container.scrollTop).toBe(0);
    expect(onItemClick).toHaveBeenCalledTimes(1);
  });

  it('scrolls 1:1 on slow mouse drag and suppresses the trailing click', () => {
    const onItemClick = vi.fn();
    render(<DragScrollHarness onItemClick={onItemClick} />);
    const container = screen.getByTestId('scroll-container');
    const button = screen.getByRole('button', { name: 'Movie Row' });
    container.scrollTop = 50;

    fireEvent.pointerDown(container, { pointerId: 1, pointerType: 'mouse', button: 0, clientY: 200 });
    nowMs += 400;
    fireEvent.pointerMove(container, { pointerId: 1, pointerType: 'mouse', clientY: 160 });
    expect(container).toHaveAttribute('data-dragging', 'true');
    expect(container.scrollTop).toBe(90);

    nowMs += 200;
    fireEvent.pointerUp(container, { pointerId: 1, pointerType: 'mouse', clientY: 160 });
    expect(container).toHaveAttribute('data-dragging', 'false');

    fireEvent.click(button);
    expect(onItemClick).not.toHaveBeenCalled();

    fireEvent.click(button);
    expect(onItemClick).toHaveBeenCalledTimes(1);
  });

  it('accelerates fast mouse drags and applies fling momentum on release', () => {
    const frames: FrameRequestCallback[] = [];
    vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) => {
      frames.push(cb);
      return frames.length;
    });
    vi.stubGlobal('cancelAnimationFrame', vi.fn());

    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    mockScrollMetrics(container, 152_000, 420);
    vi.spyOn(container, 'getBoundingClientRect').mockReturnValue({
      top: 100,
      bottom: 520,
      left: 0,
      right: 300,
      width: 300,
      height: 420,
      x: 0,
      y: 100,
      toJSON: () => ({}),
    });
    container.scrollTop = 100;

    fireEvent.pointerDown(container, { pointerId: 2, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 2, pointerType: 'mouse', clientY: 240 });
    const afterFastDrag = container.scrollTop;
    expect(afterFastDrag - 100).toBeGreaterThan(60);

    nowMs += 10;
    fireEvent.pointerUp(container, { pointerId: 2, pointerType: 'mouse', clientY: 240 });
    expect(frames.length).toBe(1);

    nowMs += 16;
    frames[0](nowMs);
    expect(container.scrollTop).toBeGreaterThan(afterFastDrag);
  });

  it('continuously auto-scrolls faster the further the cursor is held past the panel edge', () => {
    const frames: FrameRequestCallback[] = [];
    vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) => {
      frames.push(cb);
      return frames.length;
    });
    vi.stubGlobal('cancelAnimationFrame', vi.fn());

    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    mockScrollMetrics(container, 152_000, 420);
    vi.spyOn(container, 'getBoundingClientRect').mockReturnValue({
      top: 200,
      bottom: 620,
      left: 0,
      right: 300,
      width: 300,
      height: 420,
      x: 0,
      y: 200,
      toJSON: () => ({}),
    });
    container.scrollTop = 100;

    fireEvent.pointerDown(container, { pointerId: 4, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 4, pointerType: 'mouse', clientY: 180 });

    const beforeNearEdge = container.scrollTop;
    nowMs += 16;
    frames[frames.length - 1](nowMs);
    const nearEdgeDelta = container.scrollTop - beforeNearEdge;
    expect(nearEdgeDelta).toBeGreaterThan(0);

    fireEvent.pointerMove(container, { pointerId: 4, pointerType: 'mouse', clientY: 40 });
    const beforeFarEdge = container.scrollTop;
    nowMs += 16;
    frames[frames.length - 1](nowMs);
    const farEdgeDelta = container.scrollTop - beforeFarEdge;
    expect(farEdgeDelta).toBeGreaterThan(nearEdgeDelta);

    fireEvent.pointerUp(container, { pointerId: 4, pointerType: 'mouse', clientY: 40 });
  });

  it('cancels active drag momentum on wheel without hijacking native mouse-wheel scroll', () => {
    const cancelSpy = vi.fn();
    vi.stubGlobal('requestAnimationFrame', vi.fn(() => 7));
    vi.stubGlobal('cancelAnimationFrame', cancelSpy);

    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    container.scrollTop = 100;

    fireEvent.pointerDown(container, { pointerId: 2, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 2, pointerType: 'mouse', clientY: 240 });
    nowMs += 10;
    fireEvent.pointerUp(container, { pointerId: 2, pointerType: 'mouse', clientY: 240 });

    const scrollBeforeWheel = container.scrollTop;
    fireEvent.wheel(container, { deltaY: 100, deltaMode: 0 });
    expect(cancelSpy).toHaveBeenCalledWith(7);
    expect(container.scrollTop).toBe(scrollBeforeWheel);
  });

  it('ignores touch pointers so native mobile scrolling remains untouched', () => {
    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    container.scrollTop = 40;

    fireEvent.pointerDown(container, { pointerId: 3, pointerType: 'touch', button: 0, clientY: 200 });
    fireEvent.pointerMove(container, { pointerId: 3, pointerType: 'touch', clientY: 100 });
    fireEvent.pointerUp(container, { pointerId: 3, pointerType: 'touch', clientY: 100 });

    expect(container.scrollTop).toBe(40);
    expect(container).toHaveAttribute('data-dragging', 'false');
  });

  it('adapts drag acceleration to list length so short lists do not jump to the bottom', () => {
    const { rerender } = render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');

    mockScrollMetrics(container, 2_280, 420);
    container.scrollTop = 100;
    fireEvent.pointerDown(container, { pointerId: 5, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 5, pointerType: 'mouse', clientY: 220 });
    const shortListDelta = container.scrollTop - 100;
    fireEvent.pointerUp(container, { pointerId: 5, pointerType: 'mouse', clientY: 220 });

    rerender(<DragScrollHarness onItemClick={vi.fn()} />);
    mockScrollMetrics(container, 152_000, 420);
    container.scrollTop = 100;
    fireEvent.pointerDown(container, { pointerId: 6, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 6, pointerType: 'mouse', clientY: 220 });
    const longListDelta = container.scrollTop - 100;
    fireEvent.pointerUp(container, { pointerId: 6, pointerType: 'mouse', clientY: 220 });

    expect(shortListDelta).toBeGreaterThanOrEqual(80);
    expect(shortListDelta).toBeLessThan(150);
    expect(longListDelta).toBeGreaterThan(shortListDelta * 4);
  });

  it('ignores non-primary mouse buttons so middle-click autoscroll is not intercepted', () => {
    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    container.scrollTop = 40;

    fireEvent.pointerDown(container, { pointerId: 7, pointerType: 'mouse', button: 1, clientY: 200 });
    fireEvent.pointerMove(container, { pointerId: 7, pointerType: 'mouse', clientY: 100 });
    fireEvent.pointerUp(container, { pointerId: 7, pointerType: 'mouse', clientY: 100 });

    expect(container.scrollTop).toBe(40);
    expect(container).toHaveAttribute('data-dragging', 'false');
  });
});
