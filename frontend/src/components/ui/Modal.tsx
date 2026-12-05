import { useCallback, useEffect, useRef, type ReactNode } from 'react';

interface ModalProps {
  titleId: string;
  onClose: () => void;
  closeDisabled?: boolean;
  panelClassName?: string;
  wrapperClassName?: string;
  backdropOverlay?: ReactNode;
  sideControls?: ReactNode;
  onPanelElement?: (element: HTMLDivElement | null) => void;
  children: ReactNode;
}

const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])';

export function Modal({
  titleId,
  onClose,
  closeDisabled = false,
  panelClassName = 'neo-panel-purple max-w-md',
  wrapperClassName = 'w-fit max-w-full',
  backdropOverlay,
  sideControls,
  onPanelElement,
  children,
}: ModalProps) {
  const panelRef = useRef<HTMLDivElement | null>(null);
  const onCloseRef = useRef(onClose);
  const onPanelElementRef = useRef(onPanelElement);

  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    onPanelElementRef.current = onPanelElement;
  }, [onPanelElement]);

  const setPanelRef = useCallback((node: HTMLDivElement | null) => {
    panelRef.current = node;
    onPanelElementRef.current?.(node);
  }, []);

  useEffect(() => {
    const previousFocus = document.activeElement as HTMLElement | null;
    const prevBodyOverflow = document.body.style.overflow;
    const prevHtmlOverflow = document.documentElement.style.overflow;
    document.body.style.overflow = 'hidden';
    document.documentElement.style.overflow = 'hidden';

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
      document.body.style.overflow = prevBodyOverflow;
      document.documentElement.style.overflow = prevHtmlOverflow;
      previousFocus?.focus?.();
    };
  }, [closeDisabled]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center overflow-hidden bg-black/80 p-4 pt-6 sm:pt-10 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      onMouseDown={(event) => {
        if (!closeDisabled && event.target === event.currentTarget) {
          onClose();
        }
      }}
    >
      <div className={`relative z-10 flex items-center justify-center ${wrapperClassName}`}>
        {sideControls}
        {backdropOverlay}
        <div
          ref={setPanelRef}
          tabIndex={-1}
          className={`relative z-10 flex max-h-[85vh] w-full flex-col overflow-hidden p-5 outline-none ${panelClassName}`}
        >
          {children}
        </div>
      </div>
    </div>
  );
}
