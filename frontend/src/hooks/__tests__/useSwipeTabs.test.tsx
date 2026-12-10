import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useSwipeTabs } from '../useSwipeTabs';
import { Modal } from '../../components/ui/Modal';

function SwipeHarness({
  onSwipeLeft,
  onSwipeRight,
  disabled = false,
}: {
  onSwipeLeft: () => void;
  onSwipeRight: () => void;
  disabled?: boolean;
}) {
  const { swipeHandlers } = useSwipeTabs({ onSwipeLeft, onSwipeRight, disabled });
  return (
    <div data-testid="swipe-area" {...swipeHandlers}>
      <p>Swipe content</p>
      <input aria-label="Search" />
      <div data-no-swipe data-testid="no-swipe-zone">
        Ignored zone
      </div>
    </div>
  );
}

function swipe(
  target: HTMLElement,
  start: { x: number; y: number },
  end: { x: number; y: number },
) {
  fireEvent.touchStart(target, {
    touches: [{ clientX: start.x, clientY: start.y }],
  });
  fireEvent.touchEnd(target, {
    changedTouches: [{ clientX: end.x, clientY: end.y }],
  });
}

describe('useSwipeTabs', () => {
  it('triggers onSwipeLeft for a clear left swipe and onSwipeRight for a clear right swipe', () => {
    const onSwipeLeft = vi.fn();
    const onSwipeRight = vi.fn();
    render(<SwipeHarness onSwipeLeft={onSwipeLeft} onSwipeRight={onSwipeRight} />);

    const area = screen.getByTestId('swipe-area');
    swipe(area, { x: 240, y: 120 }, { x: 140, y: 126 });
    expect(onSwipeLeft).toHaveBeenCalledTimes(1);
    expect(onSwipeRight).not.toHaveBeenCalled();

    swipe(area, { x: 120, y: 120 }, { x: 220, y: 115 });
    expect(onSwipeRight).toHaveBeenCalledTimes(1);
  });

  it('ignores short swipes and vertical scrolls', () => {
    const onSwipeLeft = vi.fn();
    const onSwipeRight = vi.fn();
    render(<SwipeHarness onSwipeLeft={onSwipeLeft} onSwipeRight={onSwipeRight} />);

    const area = screen.getByTestId('swipe-area');
    swipe(area, { x: 200, y: 100 }, { x: 170, y: 100 });
    swipe(area, { x: 200, y: 100 }, { x: 120, y: 220 });

    expect(onSwipeLeft).not.toHaveBeenCalled();
    expect(onSwipeRight).not.toHaveBeenCalled();
  });

  it('ignores swipes when disabled', () => {
    const onSwipeLeft = vi.fn();
    const onSwipeRight = vi.fn();
    render(<SwipeHarness onSwipeLeft={onSwipeLeft} onSwipeRight={onSwipeRight} disabled />);

    const area = screen.getByTestId('swipe-area');
    swipe(area, { x: 240, y: 120 }, { x: 120, y: 120 });

    expect(onSwipeLeft).not.toHaveBeenCalled();
    expect(onSwipeRight).not.toHaveBeenCalled();
  });

  it('ignores swipes starting inside inputs or data-no-swipe elements', () => {
    const onSwipeLeft = vi.fn();
    const onSwipeRight = vi.fn();
    render(<SwipeHarness onSwipeLeft={onSwipeLeft} onSwipeRight={onSwipeRight} />);

    swipe(screen.getByLabelText('Search'), { x: 240, y: 120 }, { x: 120, y: 120 });
    swipe(screen.getByTestId('no-swipe-zone'), { x: 240, y: 120 }, { x: 120, y: 120 });

    expect(onSwipeLeft).not.toHaveBeenCalled();
    expect(onSwipeRight).not.toHaveBeenCalled();
  });

  it('does not leak swipes from inside a Modal to an outer swipe container', () => {
    const outerLeft = vi.fn();
    const outerRight = vi.fn();
    const modalLeft = vi.fn();
    const modalRight = vi.fn();

    function OuterWithModal() {
      const outer = useSwipeTabs({ onSwipeLeft: outerLeft, onSwipeRight: outerRight });
      const inner = useSwipeTabs({ onSwipeLeft: modalLeft, onSwipeRight: modalRight });

      return (
        <div data-testid="outer-area" {...outer.swipeHandlers}>
          <Modal titleId="swipe-modal-title" onClose={vi.fn()}>
            <h2 id="swipe-modal-title">Nested Modal</h2>
            <div data-testid="modal-swipe-area" {...inner.swipeHandlers}>
              Swipe inside modal
            </div>
          </Modal>
        </div>
      );
    }

    render(<OuterWithModal />);

    swipe(screen.getByTestId('modal-swipe-area'), { x: 240, y: 120 }, { x: 120, y: 120 });
    expect(modalLeft).toHaveBeenCalledTimes(1);
    expect(outerLeft).not.toHaveBeenCalled();

    swipe(screen.getByRole('dialog'), { x: 120, y: 120 }, { x: 240, y: 120 });
    expect(outerRight).not.toHaveBeenCalled();
  });
});
