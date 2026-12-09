import { useCallback, useEffect, useRef, type ReactNode } from 'react';
import { registerModalHistory } from '../../utils/modalHistory';

interface ModalProps {
  titleId: string;
  onClose: () => void;
  closeDisabled?: boolean;
  mobileFullScreen?: boolean;
  panelClassName?: string;
  wrapperClassName?: string;
  backdropOverlay?: ReactNode;
  sideControls?: ReactNode;
  onPanelElement?: (element: HTMLDivElement | null) => void;
  children: ReactNode;
}

const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])';

let openModalCount = 0;
let savedOverflow: { body: string; html: string } | null = null;

export function acquireModalBackdropLock(): () => void {
  if (typeof document === 'undefined') {
    return () => {};
  }
  if (openModalCount === 0) {
    savedOverflow = {
      body: document.body.style.overflow,
      html: document.documentElement.style.overflow,
    };
    document.body.style.overflow = 'hidden';
    document.documentElement.style.overflow = 'hidden';
    document.body.dataset.modalOpen = 'true';
  }
  openModalCount += 1;

  let released = false;
  return () => {
    if (released) return;
    released = true;
    openModalCount = Math.max(0, openModalCount - 1);
    if (openModalCount === 0) {
      if (savedOverflow) {
        document.body.style.overflow = savedOverflow.body;
        document.documentElement.style.overflow = savedOverflow.html;
        savedOverflow = null;
      }
      delete document.body.dataset.modalOpen;
    }
  };
}

export function Modal({
  titleId,
  onClose,
  closeDisabled = false,
  mobileFullScreen = false,
  panelClassName = 'neo-panel-purple max-w-md',
  wrapperClassName = 'w-fit max-w-full',
  backdropOverlay,
  sideControls,
  onPanelElement,
  children,
}: ModalProps) {
  const panelRef = useRef<HTMLDivElement | null>(null);
  const onCloseRef = useRef(onClose);
  const closeDisabledRef = useRef(closeDisabled);
  const onPanelElementRef = useRef(onPanelElement);

  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    closeDisabledRef.current = closeDisabled;
  }, [closeDisabled]);

  useEffect(() => {
    onPanelElementRef.current = onPanelElement;
  }, [onPanelElement]);

  useEffect(
    () =>
      registerModalHistory({
        onClose: () => onCloseRef.current(),
        isCloseDisabled: () => closeDisabledRef.current,
      }),
    [],
  );

  const setPanelRef = useCallback((node: HTMLDivElement | null) => {
    panelRef.current = node;
    onPanelElementRef.current?.(node);
  }, []);

  useEffect(() => {
    const previousFocus = document.activeElement as HTMLElement | null;
    const releaseLock = acquireModalBackdropLock();

    const panel = panelRef.current;
    if (panel) {
      const focusables = panel.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR);
      const initialTarget = focusables[0] ?? panel;
      initialTarget.focus();
    }

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !closeDisabled) {
        event.stopPropagation();
        onCloseRef.current();
        return;
      }
      if (event.key === 'Tab' && panel) {
        const focusables = Array.from(panel.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR));
        if (focusables.length === 0) {
          event.preventDefault();
          return;
        }
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      releaseLock();
      previousFocus?.focus?.();
    };
  }, [closeDisabled]);

  const overlayPaddingClass = mobileFullScreen
    ? 'p-0 sm:p-4 sm:pt-10'
    : 'p-4 pt-6 sm:pt-10';
  const mobileWrapperClass = mobileFullScreen ? 'h-[100dvh] sm:h-auto' : '';
  const mobilePanelClass = mobileFullScreen
    ? 'modal-mobile-fullscreen h-[100dvh] max-h-[100dvh] pt-[env(safe-area-inset-top)] pb-[env(safe-area-inset-bottom)] sm:h-auto sm:max-h-[85dvh] sm:pt-5 sm:pb-5'
    : 'max-h-[90dvh] sm:max-h-[85dvh]';

  return (
    <div
      className={`fixed inset-0 z-50 flex items-start justify-center overflow-hidden bg-[#04010C]/85 ${overlayPaddingClass}`}
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      onMouseDown={(event) => {
        if (!closeDisabled && event.target === event.currentTarget) {
          onClose();
        }
      }}
    >
      <div
        className={`relative z-10 flex items-center justify-center ${mobileWrapperClass} ${wrapperClassName}`}
      >
        {sideControls}
        {backdropOverlay}
        <div
          ref={setPanelRef}
          tabIndex={-1}
          className={`relative z-10 flex w-full flex-col overflow-hidden p-5 outline-none ${mobilePanelClass} ${panelClassName}`}
        >
          {children}
        </div>
      </div>
    </div>
  );
}
