import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { UndoStackApi } from '../useUndoStack';
import { isEditableTarget, resolveUndoShortcut, useUndoShortcuts } from '../useUndoShortcuts';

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
    notice: null,
    ...overrides,
  };
}

function Harness({ stack }: { stack: UndoStackApi }) {
  useUndoShortcuts(stack);
  return (
    <div>
      <input aria-label="text" />
      <textarea aria-label="area" />
      <select aria-label="pick">
        <option>a</option>
      </select>
      <div contentEditable suppressContentEditableWarning aria-label="editable" tabIndex={0} />
      <button type="button">plain</button>
    </div>
  );
}

describe('useUndoShortcuts', () => {
  it('maps Ctrl/Cmd+Z to undo and Ctrl+Y, Ctrl/Cmd+Shift+Z to redo', () => {
    const stack: UndoStackApi = makeStack();
    render(<Harness stack={stack} />);

    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
    fireEvent.keyDown(document.body, { key: 'z', metaKey: true });
    expect(stack.undo).toHaveBeenCalledTimes(2);
    expect(stack.undo).toHaveBeenCalledWith('keyboard');

    fireEvent.keyDown(document.body, { key: 'y', ctrlKey: true });
    fireEvent.keyDown(document.body, { key: 'Z', metaKey: true, shiftKey: true });
    fireEvent.keyDown(document.body, { key: 'Z', ctrlKey: true, shiftKey: true });
    expect(stack.redo).toHaveBeenCalledTimes(3);
  });

  it('ignores shortcuts inside input, textarea, select and contenteditable', () => {
    const stack: UndoStackApi = makeStack();
    render(<Harness stack={stack} />);

    fireEvent.keyDown(screen.getByLabelText('text'), { key: 'z', ctrlKey: true });
    fireEvent.keyDown(screen.getByLabelText('area'), { key: 'z', metaKey: true });
    fireEvent.keyDown(screen.getByLabelText('pick'), { key: 'y', ctrlKey: true });
    fireEvent.keyDown(screen.getByLabelText('editable'), { key: 'z', ctrlKey: true });

    expect(stack.undo).not.toHaveBeenCalled();
    expect(stack.redo).not.toHaveBeenCalled();
  });

  it('works when a plain button has focus', () => {
    const stack: UndoStackApi = makeStack();
    render(<Harness stack={stack} />);
    fireEvent.keyDown(screen.getByText('plain'), { key: 'z', ctrlKey: true });
    expect(stack.undo).toHaveBeenCalledTimes(1);
  });

  it('ignores key repeat, bare keys and Alt combos', () => {
    const stack: UndoStackApi = makeStack();
    render(<Harness stack={stack} />);

    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true, repeat: true });
    fireEvent.keyDown(document.body, { key: 'z' });
    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true, altKey: true });
    fireEvent.keyDown(document.body, { key: 'y', metaKey: true });

    expect(stack.undo).not.toHaveBeenCalled();
    expect(stack.redo).not.toHaveBeenCalled();
  });

  it('registers no listener when disabled (Guest Mode)', () => {
    const stack: UndoStackApi = makeStack({ enabled: false });
    render(<Harness stack={stack} />);
    fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
    expect(stack.undo).not.toHaveBeenCalled();
  });

  it('resolveUndoShortcut and isEditableTarget handle edge cases', () => {
    expect(resolveUndoShortcut(new KeyboardEvent('keydown', { key: 'y', ctrlKey: true, shiftKey: true }))).toBeNull();
    expect(isEditableTarget(null)).toBe(false);
    const locked: HTMLDivElement = document.createElement('div');
    locked.setAttribute('contenteditable', 'false');
    expect(isEditableTarget(locked)).toBe(false);
  });
});
