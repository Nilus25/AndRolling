export interface ModalHistoryOptions {
  onClose: () => void;
  isCloseDisabled: () => boolean;
}

interface ModalHistoryEntry {
  id: number;
  onClose: () => void;
  isCloseDisabled: () => boolean;
  closedByPopstate: boolean;
}

const MODAL_HISTORY_KEY = '__andRollingModalId';

let nextModalId = 1;
const stack: ModalHistoryEntry[] = [];
const unmountedHistoryIds = new Set<number>();
let listenerAttached = false;

function readModalIdFromState(state: unknown): number | null {
  if (!state || typeof state !== 'object' || !(MODAL_HISTORY_KEY in state)) {
    return null;
  }
  const value = (state as Record<string, unknown>)[MODAL_HISTORY_KEY];
  return typeof value === 'number' ? value : null;
}

function buildModalState(id: number): Record<string, unknown> {
  const currentState = window.history.state;
  const baseState =
    currentState && typeof currentState === 'object' ? (currentState as Record<string, unknown>) : {};
  return {
    ...baseState,
    [MODAL_HISTORY_KEY]: id,
  };
}

function pushModalState(id: number): void {
  window.history.pushState(buildModalState(id), '', window.location.href);
}

function detachListenerIfEmpty(): void {
  if (stack.length === 0 && listenerAttached) {
    window.removeEventListener('popstate', handlePopState);
    listenerAttached = false;
  }
}

function handlePopState(event: PopStateEvent): void {
  const top = stack[stack.length - 1];
  if (!top) {
    return;
  }
  const restoredId = readModalIdFromState(event.state);
  if (top.id === restoredId) {
    return;
  }
  if (restoredId !== null && unmountedHistoryIds.delete(restoredId)) {
    pushModalState(top.id);
    return;
  }
  if (top.isCloseDisabled()) {
    pushModalState(top.id);
    return;
  }
  top.closedByPopstate = true;
  stack.pop();
  detachListenerIfEmpty();
  top.onClose();
}

/**
 * Registers a mounted modal on the LIFO History API stack so browser Back,
 * Android Back, and mobile edge-swipe-back close only the topmost modal.
 */
export function registerModalHistory(options: ModalHistoryOptions): () => void {
  if (typeof window === 'undefined') {
    return () => {};
  }

  const entry: ModalHistoryEntry = {
    id: nextModalId++,
    onClose: options.onClose,
    isCloseDisabled: options.isCloseDisabled,
    closedByPopstate: false,
  };

  stack.push(entry);
  if (!listenerAttached) {
    window.addEventListener('popstate', handlePopState);
    listenerAttached = true;
  }
  pushModalState(entry.id);

  return () => {
    const index = stack.findIndex((item) => item.id === entry.id);
    if (index !== -1) {
      stack.splice(index, 1);
    }
    detachListenerIfEmpty();

    if (!entry.closedByPopstate && readModalIdFromState(window.history.state) === entry.id) {
      unmountedHistoryIds.add(entry.id);
      window.history.back();
    }
  };
}

export function __resetModalHistoryForTests(): void {
  stack.length = 0;
  unmountedHistoryIds.clear();
  nextModalId = 1;
  if (typeof window !== 'undefined' && listenerAttached) {
    window.removeEventListener('popstate', handlePopState);
  }
  listenerAttached = false;
}
