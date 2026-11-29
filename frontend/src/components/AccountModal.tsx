import { useState, type FormEvent } from 'react';
import { Check, Download, KeyRound, Sparkles, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import type { QueryFlavor } from '../types/api';
import { MIN_PASSWORD_LENGTH } from '../utils/constants';
import { triggerBlobDownload } from '../utils/download';
import { getErrorMessage } from '../utils/errors';
import { QUERY_FLAVORS } from '../utils/query';
import { ErrorBanner } from './ui/ErrorBanner';
import { Modal } from './ui/Modal';

interface AccountModalProps {
  username: string;
  queryFlavor: QueryFlavor;
  onFlavorUpdated: (next: QueryFlavor) => void;
  onClose: () => void;
  apiClient?: ApiClient;
}

export function AccountModal({
  username,
  queryFlavor,
  onFlavorUpdated,
  onClose,
  apiClient = api,
}: AccountModalProps) {
  const [selectedFlavor, setSelectedFlavor] = useState<QueryFlavor>(queryFlavor);
  const [savingFlavor, setSavingFlavor] = useState(false);
  const [flavorError, setFlavorError] = useState<string | null>(null);
  const [flavorSaved, setFlavorSaved] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [passwordSuccess, setPasswordSuccess] = useState(false);

  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const [exportSuccess, setExportSuccess] = useState(false);

  const handleSelectFlavor = async (next: QueryFlavor) => {
    const previous = selectedFlavor;
    setSelectedFlavor(next);
    setFlavorError(null);
    setFlavorSaved(false);
    setSavingFlavor(true);
    try {
      const updated = await apiClient.updatePreferences(next);
      onFlavorUpdated(updated.queryFlavor);
      setFlavorSaved(true);
    } catch (err: unknown) {
      setSelectedFlavor(previous);
      setFlavorError(getErrorMessage(err));
    } finally {
      setSavingFlavor(false);
    }
  };

  const handleChangePassword = async (e: FormEvent) => {
    e.preventDefault();
    setPasswordError(null);
    setPasswordSuccess(false);

    if (newPassword.length < MIN_PASSWORD_LENGTH) {
      setPasswordError(`New password must be at least ${MIN_PASSWORD_LENGTH} characters.`);
      return;
    }
    if (newPassword !== confirmPassword) {
      setPasswordError('New password and confirmation do not match.');
      return;
    }
    if (newPassword === currentPassword) {
      setPasswordError('New password must be different from your current password.');
      return;
    }

    setSavingPassword(true);
    try {
      await apiClient.changePassword(currentPassword, newPassword);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPasswordSuccess(true);
    } catch (err: unknown) {
      setPasswordError(getErrorMessage(err));
    } finally {
      setSavingPassword(false);
    }
  };

  const handleExport = async () => {
    setExportError(null);
    setExportSuccess(false);
    setExporting(true);
    try {
      const { blob, filename } = await apiClient.fetchUserExport();
      triggerBlobDownload(blob, filename);
      setExportSuccess(true);
    } catch (err: unknown) {
      setExportError(getErrorMessage(err));
    } finally {
      setExporting(false);
    }
  };

  return (
    <Modal titleId="account-modal-title" onClose={onClose} panelClassName="neo-panel-purple max-w-md">
      <div className="flex items-start justify-between gap-4 border-b border-[#B5179E]/45 pb-3">
        <div>
          <h3 id="account-modal-title" className="font-display text-lg font-extrabold text-[#39FF14]">
            Account &amp; Backup
          </h3>
          <p className="text-xs text-purple-200/80">
            Signed in as <strong className="text-white">{username}</strong>
          </p>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close account modal"
          className="rounded border border-purple-400/50 p-1 text-purple-200 hover:border-[#FF1E8A] hover:text-[#FF1E8A]"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      <div className="mt-4 space-y-5 overflow-y-auto pr-1">
        <div className="space-y-2.5">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#FF8DC7]">
              <Sparkles className="h-3.5 w-3.5 text-[#00E5FF]" aria-hidden="true" />
              <span>Query Operator Flavour</span>
            </div>
            {savingFlavor && <span className="text-[11px] font-bold text-[#FFE600]">Saving...</span>}
            {!savingFlavor && flavorSaved && (
              <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#39FF14]">
                <Check className="h-3 w-3" aria-hidden="true" />
                Saved
              </span>
            )}
          </div>
          <p className="text-xs text-purple-200/75">
            Changes how logical operators appear in the Query Constructor without altering saved filters.
          </p>
          {flavorError && (
            <ErrorBanner message={flavorError} onDismiss={() => setFlavorError(null)} compact />
          )}
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            {QUERY_FLAVORS.map((f) => {
              const active = selectedFlavor === f.id;
              return (
                <button
                  key={f.id}
                  type="button"
                  aria-pressed={active}
                  disabled={savingFlavor}
                  onClick={() => void handleSelectFlavor(f.id)}
                  className={`rounded border-2 p-2.5 text-left transition ${
                    active
                      ? 'border-[#00E5FF] bg-[#00E5FF]/15 shadow-[0_0_12px_rgba(0,229,255,0.25)]'
                      : 'border-purple-500/40 bg-[#090118] hover:border-purple-300'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className={`text-xs font-extrabold ${active ? 'text-[#00E5FF]' : 'text-white'}`}>
                      {f.name}
                    </span>
                    {active && <Check className="h-3.5 w-3.5 shrink-0 text-[#39FF14]" aria-hidden="true" />}
                  </div>
                  <p className="mt-0.5 text-[10px] text-purple-200/70">{f.tagline}</p>
                  <p className="mt-1.5 font-mono text-[10px] font-bold text-[#FFE600]">
                    Movie {f.andLabel} {f.notLabel} Romance {f.orLabel} TV
                  </p>
                </button>
              );
            })}
          </div>
        </div>

        <form onSubmit={handleChangePassword} className="border-t border-[#B5179E]/40 pt-4 space-y-3">
          <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#FF8DC7]">
            <KeyRound className="h-3.5 w-3.5 text-[#39FF14]" aria-hidden="true" />
            <span>Change Password</span>
          </div>

          {passwordError && (
            <ErrorBanner message={passwordError} onDismiss={() => setPasswordError(null)} compact />
          )}
          {passwordSuccess && (
            <div
              role="status"
              className="flex items-center gap-1.5 rounded border border-[#39FF14] bg-[#07240D] px-3 py-2 text-xs font-semibold text-[#39FF14]"
            >
              <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>Password updated successfully.</span>
            </div>
          )}

          <div className="space-y-2 text-xs">
            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/85">Current Password</span>
              <input
                type="password"
                required
                autoComplete="current-password"
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                className="w-full rounded border border-[#B5179E]/60 bg-[#090118] px-3 py-2 text-white outline-none focus:border-[#39FF14]"
              />
            </label>

            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/85">New Password</span>
              <input
                type="password"
                required
                minLength={MIN_PASSWORD_LENGTH}
                autoComplete="new-password"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder={`At least ${MIN_PASSWORD_LENGTH} characters`}
                className="w-full rounded border border-[#B5179E]/60 bg-[#090118] px-3 py-2 text-white outline-none focus:border-[#39FF14]"
              />
            </label>

            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/85">Confirm New Password</span>
              <input
                type="password"
                required
                minLength={MIN_PASSWORD_LENGTH}
                autoComplete="new-password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                className="w-full rounded border border-[#B5179E]/60 bg-[#090118] px-3 py-2 text-white outline-none focus:border-[#39FF14]"
              />
            </label>
          </div>

          <button
            type="submit"
            disabled={savingPassword}
            className="w-full rounded border-2 border-[#39FF14] bg-[#39FF14] px-3 py-2 text-xs font-extrabold text-[#090118] transition hover:bg-[#6CFF4D] disabled:opacity-50"
          >
            {savingPassword ? 'Updating...' : 'Update Password'}
          </button>
        </form>

        <div className="border-t border-[#B5179E]/40 pt-4 space-y-2.5">
          <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#FF8DC7]">
            <Download className="h-3.5 w-3.5 text-[#00E5FF]" aria-hidden="true" />
            <span>Export My Data</span>
          </div>
          <p className="text-xs text-purple-200/75">
            Download a JSON backup of your seen history, owned watchlists, and subscribed list summaries.
          </p>

          {exportError && (
            <ErrorBanner message={exportError} onDismiss={() => setExportError(null)} compact />
          )}
          {exportSuccess && (
            <div
              role="status"
              className="flex items-center gap-1.5 rounded border border-[#00E5FF] bg-[#041F29] px-3 py-2 text-xs font-semibold text-[#00E5FF]"
            >
              <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>Backup downloaded.</span>
            </div>
          )}

          <button
            type="button"
            onClick={() => void handleExport()}
            disabled={exporting}
            className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-[#00E5FF] bg-[#090118] px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#090118] disabled:opacity-50"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{exporting ? 'Preparing Backup...' : 'Download JSON Backup'}</span>
          </button>
        </div>
      </div>
    </Modal>
  );
}
