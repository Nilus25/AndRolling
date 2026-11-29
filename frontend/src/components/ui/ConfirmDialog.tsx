import { AlertTriangle } from 'lucide-react';
import { Modal } from './Modal';

interface ConfirmDialogProps {
  title: string;
  description: string;
  confirmLabel?: string;
  busy?: boolean;
  onConfirm: () => Promise<void> | void;
  onCancel: () => void;
}

export function ConfirmDialog({
  title,
  description,
  confirmLabel = 'Delete',
  busy = false,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  return (
    <Modal titleId="confirm-dialog-title" onClose={onCancel} closeDisabled={busy} panelClassName="neo-panel-pink max-w-sm">
      <div className="space-y-4">
        <div className="flex items-start gap-3">
          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded border-2 border-[#FF2E54] bg-[#290510] text-[#FF2E54]">
            <AlertTriangle className="h-5 w-5" />
          </div>
          <div className="space-y-1">
            <h3 id="confirm-dialog-title" className="font-display text-base font-extrabold text-white">
              {title}
            </h3>
            <p className="text-xs text-purple-200/85">{description}</p>
          </div>
        </div>

        <div className="flex justify-end gap-2 pt-1">
          <button
            type="button"
            disabled={busy}
            onClick={onCancel}
            className="rounded border-2 border-purple-400/50 px-3 py-1.5 text-xs font-bold text-purple-200 hover:border-white disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={() => void onConfirm()}
            className="rounded border-2 border-[#FF2E54] bg-[#FF2E54] px-3.5 py-1.5 text-xs font-extrabold text-white hover:brightness-110 disabled:opacity-50"
          >
            {busy ? 'Working...' : confirmLabel}
          </button>
        </div>
      </div>
    </Modal>
  );
}
