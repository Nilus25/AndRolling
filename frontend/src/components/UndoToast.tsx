import { useEffect, useRef, useState } from 'react';
import { Redo2, Undo2, X } from 'lucide-react';
import { useI18n } from '../i18n';
import type { UndoNotice, UndoStackApi } from '../hooks/useUndoStack';

export const UNDO_TOAST_DURATION_MS = 6000;

interface UndoToastProps {
  stack: UndoStackApi;
  durationMs?: number;
}

function buildMessageKey(kind: UndoNotice['kind']): 'undo.undone' | 'undo.redone' | null {
  if (kind === 'undone') return 'undo.undone';
  if (kind === 'redone') return 'undo.redone';
  return null;
}

export function UndoToast({ stack, durationMs = UNDO_TOAST_DURATION_MS }: UndoToastProps) {
  const { t } = useI18n();
  const { notice, dismissNotice, undo, redo, canUndo, canRedo, busy } = stack;
  const [paused, setPaused] = useState<boolean>(false);
  const timerRef = useRef<number | null>(null);
  const noticeId: number | null = notice ? notice.id : null;

  useEffect(() => {
    if (noticeId === null || paused) return undefined;
    timerRef.current = window.setTimeout(() => {
      dismissNotice();
    }, durationMs);
    return () => {
      if (timerRef.current !== null) {
        window.clearTimeout(timerRef.current);
        timerRef.current = null;
      }
    };
  }, [noticeId, paused, durationMs, dismissNotice]);

  if (!stack.enabled || !notice) return null;

  const messageKey: 'undo.undone' | 'undo.redone' | null = buildMessageKey(notice.kind);
  const message: string = messageKey ? t(messageKey, { label: notice.label }) : notice.label;
  const showRedoAction: boolean = notice.kind === 'undone';
  const actionAvailable: boolean = showRedoAction ? canRedo : canUndo;

  const handleAction = (): void => {
    if (showRedoAction) {
      void redo('toast');
    } else {
      void undo('toast');
    }
  };

  return (
    <div
      role="status"
      aria-live="polite"
      aria-label={t('undo.regionLabel')}
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
      onFocus={() => setPaused(true)}
      onBlur={() => setPaused(false)}
      className="pointer-events-none fixed inset-x-0 bottom-[calc(env(safe-area-inset-bottom)+4.75rem)] z-50 flex justify-center px-4 lg:bottom-6"
    >
      <div className="pointer-events-auto flex w-full max-w-md items-center gap-2 rounded border-2 border-[#00E5FF]/60 bg-[#061326] py-1.5 pl-4 pr-1.5 text-xs font-semibold text-white shadow-[0_6px_24px_rgba(0,0,0,0.55)]">
        <span className="min-w-0 flex-1 truncate">{message}</span>
        <button
          type="button"
          onClick={handleAction}
          disabled={busy || !actionAvailable}
          className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center gap-1.5 rounded border-2 border-[#00E5FF]/60 bg-[#061326] px-3 font-extrabold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40 disabled:hover:bg-[#061326] disabled:hover:text-[#00E5FF]"
        >
          {showRedoAction ? (
            <Redo2 className="h-4 w-4" aria-hidden="true" />
          ) : (
            <Undo2 className="h-4 w-4" aria-hidden="true" />
          )}
          <span>{showRedoAction ? t('undo.redo') : t('undo.undo')}</span>
        </button>
        <button
          type="button"
          onClick={dismissNotice}
          aria-label={t('undo.dismiss')}
          className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded text-purple-200/80 transition hover:bg-white/10 hover:text-white"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
