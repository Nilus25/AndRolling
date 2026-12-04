import { useCallback, useMemo, useRef, useState } from 'react';

export const UNDO_STACK_LIMIT = 20;

export interface UndoSecondaryAction {
  label: string;
  onClick: () => void;
}

export interface UndoCommand {
  label: string;
  undo: () => Promise<void>;
  redo: () => Promise<void>;
  secondaryAction?: UndoSecondaryAction;
}

export type UndoSource = 'keyboard' | 'toast';

export type UndoNoticeKind = 'pushed' | 'undone' | 'redone';

export interface UndoNotice {
  id: number;
  kind: UndoNoticeKind;
  label: string;
  secondaryAction?: UndoSecondaryAction;
}

interface UseUndoStackOptions {
  enabled: boolean;
  limit?: number;
}

export interface UndoStackApi {
  enabled: boolean;
  push: (command: UndoCommand) => void;
  undo: (source: UndoSource) => Promise<void>;
  redo: (source: UndoSource) => Promise<void>;
  clear: () => void;
  dismissNotice: () => void;
  canUndo: boolean;
  canRedo: boolean;
  busy: boolean;
  notice: UndoNotice | null;
}

export function useUndoStack({
  enabled,
  limit = UNDO_STACK_LIMIT,
}: UseUndoStackOptions): UndoStackApi {
  const pastRef = useRef<UndoCommand[]>([]);
  const futureRef = useRef<UndoCommand[]>([]);
  const busyRef = useRef<boolean>(false);
  const generationRef = useRef<number>(0);
  const noticeIdRef = useRef<number>(0);

  const [pastSize, setPastSize] = useState<number>(0);
  const [futureSize, setFutureSize] = useState<number>(0);
  const [busy, setBusy] = useState<boolean>(false);
  const [notice, setNotice] = useState<UndoNotice | null>(null);

  const syncSizes = useCallback((): void => {
    setPastSize(pastRef.current.length);
    setFutureSize(futureRef.current.length);
  }, []);

  const showNotice = useCallback(
    (kind: UndoNoticeKind, label: string, secondaryAction?: UndoSecondaryAction): void => {
      noticeIdRef.current += 1;
      setNotice({ id: noticeIdRef.current, kind, label, secondaryAction });
    },
    [],
  );

  const push = useCallback(
    (command: UndoCommand): void => {
      if (!enabled || busyRef.current) return;
      const nextPast: UndoCommand[] = [...pastRef.current, command];
      pastRef.current = nextPast.length > limit ? nextPast.slice(nextPast.length - limit) : nextPast;
      futureRef.current = [];
      syncSizes();
      showNotice('pushed', command.label, command.secondaryAction);
    },
    [enabled, limit, showNotice, syncSizes],
  );

  const clear = useCallback((): void => {
    generationRef.current += 1;
    pastRef.current = [];
    futureRef.current = [];
    setNotice(null);
    syncSizes();
  }, [syncSizes]);

  const dismissNotice = useCallback((): void => {
    setNotice(null);
  }, []);

  const undo = useCallback(
    async (source: UndoSource): Promise<void> => {
      void source;
      if (!enabled || busyRef.current) return;
      const entry: UndoCommand | undefined = pastRef.current[pastRef.current.length - 1];
      if (!entry) return;
      const generation: number = generationRef.current;
      busyRef.current = true;
      setBusy(true);
      try {
        await entry.undo();
        if (generation === generationRef.current) {
          pastRef.current = pastRef.current.slice(0, -1);
          futureRef.current = [...futureRef.current, entry];
          syncSizes();
          showNotice('undone', entry.label);
        }
      } catch {
        return;
      } finally {
        busyRef.current = false;
        setBusy(false);
      }
    },
    [enabled, showNotice, syncSizes],
  );

  const redo = useCallback(
    async (source: UndoSource): Promise<void> => {
      void source;
      if (!enabled || busyRef.current) return;
      const entry: UndoCommand | undefined = futureRef.current[futureRef.current.length - 1];
      if (!entry) return;
      const generation: number = generationRef.current;
      busyRef.current = true;
      setBusy(true);
      try {
        await entry.redo();
        if (generation === generationRef.current) {
          futureRef.current = futureRef.current.slice(0, -1);
          pastRef.current = [...pastRef.current, entry];
          syncSizes();
          showNotice('redone', entry.label, entry.secondaryAction);
        }
      } catch {
        return;
      } finally {
        busyRef.current = false;
        setBusy(false);
      }
    },
    [enabled, showNotice, syncSizes],
  );

  return useMemo(
    (): UndoStackApi => ({
      enabled,
      push,
      undo,
      redo,
      clear,
      dismissNotice,
      canUndo: enabled && pastSize > 0,
      canRedo: enabled && futureSize > 0,
      busy,
      notice: enabled ? notice : null,
    }),
    [busy, clear, dismissNotice, enabled, futureSize, notice, pastSize, push, redo, undo],
  );
}
