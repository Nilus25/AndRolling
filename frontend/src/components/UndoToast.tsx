import { useEffect, useRef, useState } from 'react';
import { Redo2, Star, Undo2, X } from 'lucide-react';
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

  const secondaryAction =
    notice.kind === 'pushed' || notice.kind === 'redone' ? notice.secondaryAction : undefined;

  return (
    <div
      role="status"
      aria-live="polite"
      aria-label={t('undo.regionLabel')}
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
      onFocus={() => setPaused(true)}
      onBlur={() => setPaused(false)}
      className="pointer-events-none fixed inset-x-0 bottom-[calc(env(safe-area-inset-bottom)+4.75rem)] z-[70] flex justify-center px-4 lg:bottom-6"
    >
      <div className="pointer-events-auto flex w-full max-w-xl items-center gap-2 neo-toast py-1.5 pl-4 pr-1.5 text-xs font-semibold text-white">
        <span className="min-w-0 flex-1 truncate">{message}</span>
        {secondaryAction && (
          <>
            <button
              type="button"
              onClick={() => {
                dismissNotice();
                secondaryAction.onClick();
              }}
              className="inline-flex min-h-11 shrink-0 items-center justify-center gap-1.5 rounded-full border-2 border-[#9B6BFF]/85 bg-[#1B0B38] px-3.5 font-extrabold text-[#D8B4FE] transition hover:bg-[#9B6BFF] hover:text-[#090118]"
            >
              <Star className="h-3.5 w-3.5 fill-current" aria-hidden="true" />
              <span>{secondaryAction.label}</span>
            </button>
            <span aria-hidden="true" className="mx-0.5 h-6 w-px shrink-0 bg-purple-300/25" />
          </>
        )}
        <button
          type="button"
          onClick={handleAction}
          disabled={busy || !actionAvailable}
          className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center gap-1.5 rounded-full border-2 border-[#00E5FF]/70 bg-[#061326] px-4 font-extrabold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40 disabled:hover:bg-[#061326] disabled:hover:text-[#00E5FF]"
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
          className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-full text-purple-200/80 transition hover:bg-white/10 hover:text-white"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
