import { useEffect } from 'react';
import type { UndoStackApi } from './useUndoStack';

const EDITABLE_SELECTOR: string = 'input, textarea, select, [contenteditable]';

export function isEditableTarget(target: EventTarget | null): boolean {
  if (!(target instanceof Element)) return false;
  const editableAncestor: Element | null = target.closest(EDITABLE_SELECTOR);
  if (!editableAncestor) return false;
  if (editableAncestor.getAttribute('contenteditable') === 'false') return false;
  return true;
}

export type UndoShortcutAction = 'undo' | 'redo' | null;

export function resolveUndoShortcut(event: KeyboardEvent): UndoShortcutAction {
  const hasModifier: boolean = event.ctrlKey || event.metaKey;
  if (!hasModifier || event.altKey) return null;
  const key: string = event.key.toLowerCase();
  if (key === 'z') return event.shiftKey ? 'redo' : 'undo';
  if (key === 'y' && event.ctrlKey && !event.shiftKey) return 'redo';
  return null;
}

export function useUndoShortcuts(stack: UndoStackApi): void {
  const { enabled, undo, redo } = stack;

  useEffect(() => {
    if (!enabled) return undefined;

    const handleKeyDown = (event: KeyboardEvent): void => {
      if (event.repeat || isEditableTarget(event.target)) return;
      const action: UndoShortcutAction = resolveUndoShortcut(event);
      if (!action) return;
      event.preventDefault();
      if (action === 'undo') {
        void undo('keyboard');
      } else {
        void redo('keyboard');
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [enabled, undo, redo]);
}
