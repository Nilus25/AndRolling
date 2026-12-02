import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { UndoStackApi } from '../../hooks/useUndoStack';
import { UndoToast } from '../UndoToast';

function makeStack(overrides: Partial<UndoStackApi> = {}): UndoStackApi {
  return {
    enabled: true,
    push: vi.fn(),
    undo: vi.fn().mockResolvedValue(undefined),
    redo: vi.fn().mockResolvedValue(undefined),
    clear: vi.fn(),
    dismissNotice: vi.fn(),
    canUndo: true,
    canRedo: true,
    busy: false,
    notice: { id: 1, kind: 'pushed', label: 'Marked "Heat" as Seen' },
    ...overrides,
  };
}

describe('UndoToast', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('renders the label with an Undo action', () => {
    const stack: UndoStackApi = makeStack();
    render(<UndoToast stack={stack} />);
    expect(screen.getByRole('status')).toBeInTheDocument();
    expect(screen.getByText('Marked "Heat" as Seen')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /undo/i }));
    expect(stack.undo).toHaveBeenCalledWith('toast');
  });

  it('offers Redo after an undo', () => {
    const stack: UndoStackApi = makeStack({
      notice: { id: 2, kind: 'undone', label: 'Heat' },
    });
    render(<UndoToast stack={stack} />);
    expect(screen.getByText('Undone: Heat')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /redo/i }));
    expect(stack.redo).toHaveBeenCalledWith('toast');
  });

  it('auto-dismisses after the duration and pauses on hover', () => {
    const stack: UndoStackApi = makeStack();
    render(<UndoToast stack={stack} durationMs={6000} />);

    fireEvent.mouseEnter(screen.getByRole('status'));
    act(() => {
      vi.advanceTimersByTime(10000);
    });
    expect(stack.dismissNotice).not.toHaveBeenCalled();

    fireEvent.mouseLeave(screen.getByRole('status'));
    act(() => {
      vi.advanceTimersByTime(6000);
    });
    expect(stack.dismissNotice).toHaveBeenCalledTimes(1);
  });

  it('renders nothing in Guest Mode or without a notice', () => {
    const { rerender } = render(<UndoToast stack={makeStack({ enabled: false })} />);
    expect(screen.queryByRole('status')).toBeNull();
    rerender(<UndoToast stack={makeStack({ notice: null })} />);
    expect(screen.queryByRole('status')).toBeNull();
  });

  it('disables the action while busy', () => {
    render(<UndoToast stack={makeStack({ busy: true })} />);
    expect(screen.getByRole('button', { name: /undo/i })).toBeDisabled();
  });
});
