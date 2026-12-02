import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { UNDO_STACK_LIMIT, useUndoStack, type UndoCommand } from '../useUndoStack';

function makeCommand(label: string, overrides: Partial<UndoCommand> = {}): UndoCommand {
  return {
    label,
    undo: vi.fn().mockResolvedValue(undefined),
    redo: vi.fn().mockResolvedValue(undefined),
    ...overrides,
  };
}

describe('useUndoStack', () => {
  it('pushes, undoes and redoes in LIFO order', async () => {
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    const first: UndoCommand = makeCommand('first');
    const second: UndoCommand = makeCommand('second');

    act(() => {
      result.current.push(first);
      result.current.push(second);
    });
    expect(result.current.canUndo).toBe(true);
    expect(result.current.notice).toMatchObject({ kind: 'pushed', label: 'second' });

    await act(async () => {
      await result.current.undo('keyboard');
    });
    expect(second.undo).toHaveBeenCalledTimes(1);
    expect(first.undo).not.toHaveBeenCalled();
    expect(result.current.canRedo).toBe(true);
    expect(result.current.notice).toMatchObject({ kind: 'undone', label: 'second' });

    await act(async () => {
      await result.current.redo('toast');
    });
    expect(second.redo).toHaveBeenCalledTimes(1);
    expect(result.current.canRedo).toBe(false);
    expect(result.current.notice).toMatchObject({ kind: 'redone', label: 'second' });
  });

  it('clears the redo branch when a new command is pushed', async () => {
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    act(() => result.current.push(makeCommand('a')));
    await act(async () => {
      await result.current.undo('keyboard');
    });
    expect(result.current.canRedo).toBe(true);

    act(() => result.current.push(makeCommand('b')));
    expect(result.current.canRedo).toBe(false);
  });

  it('caps the stack at the limit and drops the oldest entry', async () => {
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    const commands: UndoCommand[] = Array.from({ length: UNDO_STACK_LIMIT + 3 }, (_v, i) =>
      makeCommand(`c${i}`),
    );
    act(() => {
      commands.forEach((command: UndoCommand) => result.current.push(command));
    });

    for (let i: number = 0; i < UNDO_STACK_LIMIT + 3; i += 1) {
      await act(async () => {
        await result.current.undo('keyboard');
      });
    }
    expect(commands[0].undo).not.toHaveBeenCalled();
    expect(commands[2].undo).not.toHaveBeenCalled();
    expect(commands[3].undo).toHaveBeenCalledTimes(1);
    expect(commands[UNDO_STACK_LIMIT + 2].undo).toHaveBeenCalledTimes(1);
    expect(result.current.canUndo).toBe(false);
  });

  it('clear empties both stacks and the notice', async () => {
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    act(() => result.current.push(makeCommand('a')));
    await act(async () => {
      await result.current.undo('keyboard');
    });

    act(() => result.current.clear());
    expect(result.current.canUndo).toBe(false);
    expect(result.current.canRedo).toBe(false);
    expect(result.current.notice).toBeNull();
  });

  it('ignores a second press while a command is running', async () => {
    let release!: () => void;
    const gate: Promise<void> = new Promise<void>((resolve) => {
      release = resolve;
    });
    const slow: UndoCommand = makeCommand('slow', { undo: vi.fn(() => gate) });
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    act(() => result.current.push(makeCommand('older')));
    act(() => result.current.push(slow));

    let pending!: Promise<void>;
    act(() => {
      pending = result.current.undo('keyboard');
    });
    await act(async () => {
      await result.current.undo('keyboard');
    });
    expect(slow.undo).toHaveBeenCalledTimes(1);
    expect(result.current.busy).toBe(true);

    await act(async () => {
      release();
      await pending;
    });
    expect(result.current.busy).toBe(false);
    expect(result.current.canUndo).toBe(true);
  });

  it('keeps the entry when undo throws', async () => {
    const failing: UndoCommand = makeCommand('fail', {
      undo: vi.fn().mockRejectedValue(new Error('network')),
    });
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    act(() => result.current.push(failing));

    await act(async () => {
      await result.current.undo('keyboard');
    });
    expect(result.current.canUndo).toBe(true);
    expect(result.current.canRedo).toBe(false);
    expect(result.current.busy).toBe(false);
  });

  it('does not apply a result when cleared while the command was running', async () => {
    let release!: () => void;
    const gate: Promise<void> = new Promise<void>((resolve) => {
      release = resolve;
    });
    const slow: UndoCommand = makeCommand('slow', { undo: vi.fn(() => gate) });
    const { result } = renderHook(() => useUndoStack({ enabled: true }));
    act(() => result.current.push(slow));

    let pending!: Promise<void>;
    act(() => {
      pending = result.current.undo('keyboard');
    });
    act(() => result.current.clear());
    await act(async () => {
      release();
      await pending;
    });
    expect(result.current.canRedo).toBe(false);
    expect(result.current.notice).toBeNull();
  });

  it('is inert when disabled (Guest Mode)', async () => {
    const { result } = renderHook(() => useUndoStack({ enabled: false }));
    const command: UndoCommand = makeCommand('a');
    act(() => result.current.push(command));
    expect(result.current.canUndo).toBe(false);
    expect(result.current.notice).toBeNull();

    await act(async () => {
      await result.current.undo('keyboard');
    });
    expect(command.undo).not.toHaveBeenCalled();
  });
});
