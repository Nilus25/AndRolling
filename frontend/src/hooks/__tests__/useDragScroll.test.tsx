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

  it('scrolls 1:1 on mouse drag past threshold and suppresses the trailing click', () => {
    const onItemClick = vi.fn();
    render(<DragScrollHarness onItemClick={onItemClick} />);
    const container = screen.getByTestId('scroll-container');
    const button = screen.getByRole('button', { name: 'Movie Row' });
    container.scrollTop = 50;

    fireEvent.pointerDown(container, { pointerId: 1, pointerType: 'mouse', button: 0, clientY: 200 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 1, pointerType: 'mouse', clientY: 140 });
    expect(container).toHaveAttribute('data-dragging', 'true');
    expect(container.scrollTop).toBe(110);

    nowMs += 200;
    fireEvent.pointerUp(container, { pointerId: 1, pointerType: 'mouse', clientY: 140 });
    expect(container).toHaveAttribute('data-dragging', 'false');

    fireEvent.click(button);
    expect(onItemClick).not.toHaveBeenCalled();

    fireEvent.click(button);
    expect(onItemClick).toHaveBeenCalledTimes(1);
  });

  it('applies smooth momentum after a fast flick release', () => {
    const frames: FrameRequestCallback[] = [];
    vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) => {
      frames.push(cb);
      return frames.length;
    });
    vi.stubGlobal('cancelAnimationFrame', vi.fn());

    render(<DragScrollHarness onItemClick={vi.fn()} />);
    const container = screen.getByTestId('scroll-container');
    container.scrollTop = 100;

    fireEvent.pointerDown(container, { pointerId: 2, pointerType: 'mouse', button: 0, clientY: 300 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 2, pointerType: 'mouse', clientY: 240 });
    nowMs += 16;
    fireEvent.pointerMove(container, { pointerId: 2, pointerType: 'mouse', clientY: 180 });
    nowMs += 10;
    fireEvent.pointerUp(container, { pointerId: 2, pointerType: 'mouse', clientY: 180 });

    const scrollAtRelease = container.scrollTop;
    expect(frames.length).toBe(1);

    nowMs += 16;
    frames[0](nowMs);
    expect(container.scrollTop).toBeGreaterThan(scrollAtRelease);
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
});
