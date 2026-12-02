import { Suspense, lazy, useCallback, useEffect, useState, type FormEvent } from 'react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n/I18nContext';
import type {
  AdminOverviewResponse,
  AdminUserResponse,
  UserDetailsResponse,
  WatchlistResponse,
  WatchlistUpdatePreviewResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';

const AdminTelemetryPanel = lazy(() =>
  import('./AdminTelemetryPanel').then((m) => ({ default: m.AdminTelemetryPanel })),
);

export type AdminTab = 'operations' | 'telemetry';

interface AdminPageProps {
  userDetails: UserDetailsResponse | null;
  authLoading: boolean;
  onBackToApp: () => void;
  initialTab?: AdminTab;
  onTabChange?: (tab: AdminTab) => void;
  apiClient?: ApiClient;
}

export function AdminPage({
  userDetails,
  authLoading,
  onBackToApp,
  initialTab = 'operations',
  onTabChange,
  apiClient = api,
}: AdminPageProps) {
  const { t } = useI18n();
  const [activeTab, setActiveTab] = useState<AdminTab>(initialTab);
  const [overview, setOverview] = useState<AdminOverviewResponse | null>(null);
  const [users, setUsers] = useState<AdminUserResponse[]>([]);
  const [officials, setOfficials] = useState<WatchlistResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [newName, setNewName] = useState('');
  const [newFile, setNewFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);

  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameValue, setRenameValue] = useState('');

  const [updatingWatchlistId, setUpdatingWatchlistId] = useState<string | null>(null);
  const [updateFile, setUpdateFile] = useState<File | null>(null);
  const [updatePreview, setUpdatePreview] = useState<WatchlistUpdatePreviewResponse | null>(null);

  const [resetUserId, setResetUserId] = useState<string | null>(null);
  const [resetPasswordValue, setResetPasswordValue] = useState('');

  const isAdmin = userDetails?.role === 'ADMIN';

  const loadAll = useCallback(async () => {
    if (!isAdmin) return;
    setLoading(true);
    setError(null);
    try {
      const [ov, us, off] = await Promise.all([
        apiClient.getAdminOverview(),
        apiClient.listAdminUsers(),
        apiClient.listOfficialWatchlistsAdmin(),
      ]);
      setOverview(ov);
      setUsers(us);
      setOfficials(off);
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [apiClient, isAdmin]);

  useEffect(() => {
    setActiveTab(initialTab);
  }, [initialTab]);

  const handleTabSelect = (tab: AdminTab) => {
    setActiveTab(tab);
    onTabChange?.(tab);
  };

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const handleCreateOfficial = async (e: FormEvent) => {
    e.preventDefault();
    if (!newName.trim() || !newFile) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const created = await apiClient.createOfficialWatchlist(newName.trim(), newFile);
      setNewName('');
      setNewFile(null);
      setNotice(`Created official watchlist "${created.name}".`);
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleReseed = async () => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const list = await apiClient.reseedOfficialWatchlists();
      setOfficials(list);
      setNotice('Re-seeded official watchlists from repository.');
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleRunSync = async () => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const report = await apiClient.triggerCatalogSync();
      setNotice(
        `Catalog sync completed: ${report.backfilledCount} backfilled, ${report.discoveredCount} discovered, ${report.omdbEnrichedCount} OMDb enriched.`,
      );
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleRenameSubmit = async (watchlistId: string) => {
    if (!renameValue.trim()) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await apiClient.renameOfficialWatchlist(watchlistId, renameValue.trim());
      setRenamingId(null);
      setRenameValue('');
      setNotice('Official watchlist renamed.');
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleSelectUpdateCsv = async (watchlistId: string, file: File | null) => {
    if (!file) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const preview = await apiClient.previewOfficialWatchlistCsv(watchlistId, file);
      setUpdatingWatchlistId(watchlistId);
      setUpdateFile(file);
      setUpdatePreview(preview);
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleApplyUpdateCsv = async () => {
    if (!updatingWatchlistId || !updateFile) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await apiClient.updateOfficialWatchlistCsv(updatingWatchlistId, updateFile);
      setUpdatingWatchlistId(null);
      setUpdateFile(null);
      setUpdatePreview(null);
      setNotice(`Updated "${updated.name}" (${updated.itemCount} items).`);
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteOfficial = async (wl: WatchlistResponse) => {
    if (!window.confirm(`Delete official watchlist "${wl.name}"?`)) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await apiClient.deleteOfficialWatchlist(wl.id);
      setNotice(`Deleted "${wl.name}".`);
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleToggleRole = async (u: AdminUserResponse) => {
    const nextRole = u.role === 'ADMIN' ? 'USER' : 'ADMIN';
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await apiClient.updateAdminUserRole(u.id, nextRole);
      setNotice(`Updated ${u.name} role to ${nextRole}.`);
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleResetPassword = async (userId: string) => {
    if (!resetPasswordValue) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await apiClient.resetAdminUserPassword(userId, resetPasswordValue);
      setResetUserId(null);
      setResetPasswordValue('');
      setNotice('Password reset and existing sessions invalidated.');
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteUser = async (u: AdminUserResponse) => {
    if (!window.confirm(`Delete user "${u.name}" and all their watchlists?`)) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await apiClient.deleteAdminUser(u.id);
      setNotice(`Deleted user "${u.name}".`);
      await loadAll();
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#090118] text-slate-100 p-4 sm:p-6">
      <div className="mx-auto max-w-5xl space-y-6">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-700 pb-4">
          <div>
            <h1 className="text-xl font-bold text-white">AndRolling · Admin</h1>
            <p className="text-xs text-slate-400">
              {userDetails ? `Signed in as ${userDetails.name} (${userDetails.role ?? 'USER'})` : 'Not signed in'}
            </p>
          </div>
          <div className="flex items-center gap-2">
            {isAdmin && (
              <button
                type="button"
                onClick={() => void loadAll()}
                disabled={loading || busy}
                className="rounded border border-slate-600 bg-slate-900 px-3 py-1.5 text-xs font-medium text-slate-200 hover:border-cyan-400 disabled:opacity-50"
              >
                Refresh
              </button>
            )}
            <button
              type="button"
              onClick={onBackToApp}
              className="rounded border border-cyan-500/60 bg-slate-900 px-3 py-1.5 text-xs font-medium text-cyan-300 hover:bg-cyan-950/50"
            >
              Back to Cinema
            </button>
          </div>
        </header>

        {authLoading && <p className="text-sm text-slate-400">Checking session...</p>}

        {!authLoading && !isAdmin && (
          <div className="rounded border border-red-500/50 bg-red-950/30 p-4 text-sm text-red-200">
            Admin privileges are required to view this page.
          </div>
        )}

        {error && (
          <div className="rounded border border-red-500/60 bg-red-950/40 px-3 py-2 text-xs text-red-200">
            {error}
          </div>
        )}

        {notice && (
          <div className="rounded border border-emerald-500/60 bg-emerald-950/30 px-3 py-2 text-xs text-emerald-200">
            {notice}
          </div>
        )}

        {isAdmin && (
          <nav aria-label="Admin sections" className="flex gap-2 border-b border-slate-800 pb-3">
            <button
              type="button"
              onClick={() => handleTabSelect('operations')}
              className={`rounded px-3 py-1.5 text-xs font-semibold transition ${
                activeTab === 'operations'
                  ? 'bg-[#00E5FF] text-[#090118]'
                  : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
              }`}
            >
              {t('admin.tab.operations')}
            </button>
            <button
              type="button"
              onClick={() => handleTabSelect('telemetry')}
              className={`rounded px-3 py-1.5 text-xs font-semibold transition ${
                activeTab === 'telemetry'
                  ? 'bg-[#00E5FF] text-[#090118]'
                  : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
              }`}
            >
              {t('admin.tab.telemetry')}
            </button>
          </nav>
        )}

        {isAdmin && activeTab === 'telemetry' && (
          <Suspense
            fallback={
              <div className="rounded border border-slate-700 bg-slate-900/60 p-6 text-xs text-cyan-300">
                Loading Telemetry...
              </div>
            }
          >
            <AdminTelemetryPanel apiClient={apiClient} />
          </Suspense>
        )}

        {isAdmin && activeTab === 'operations' && (
          <>
            <section className="space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-300">
                  System Overview
                </h2>
                <button
                  type="button"
                  onClick={() => void handleRunSync()}
                  disabled={busy}
                  className="rounded border border-cyan-500/60 bg-slate-800 px-3 py-1 text-xs text-cyan-200 hover:border-cyan-400 disabled:opacity-50"
                >
                  Run Sync Batch
                </button>
              </div>
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
                {[
                  ['Users', overview?.totalUsers],
                  ['Admins', overview?.totalAdmins],
                  ['Watchlists', overview?.totalWatchlists],
                  ['Official', overview?.officialWatchlists],
                  ['Media Items', overview?.totalMediaItems],
                ].map(([label, value]) => (
                  <div
                    key={String(label)}
                    className="rounded border border-slate-700 bg-slate-900/70 p-3"
                  >
                    <div className="text-[11px] uppercase text-slate-400">{label}</div>
                    <div className="mt-1 text-lg font-bold text-white">
                      {value === undefined ? '—' : value}
                    </div>
                  </div>
                ))}
              </div>
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-300">
                  Official Watchlists ({officials.length})
                </h2>
                <button
                  type="button"
                  onClick={() => void handleReseed()}
                  disabled={busy}
                  className="rounded border border-slate-600 bg-slate-800 px-3 py-1 text-xs text-slate-200 hover:border-cyan-400 disabled:opacity-50"
                >
                  Re-seed from Repo
                </button>
              </div>

              <form onSubmit={handleCreateOfficial} className="flex flex-wrap items-center gap-2 border-b border-slate-800 pb-3">
                <input
                  type="text"
                  value={newName}
                  onChange={(e) => setNewName(e.target.value)}
                  placeholder="New official watchlist name"
                  required
                  className="rounded border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs text-white focus:border-cyan-400 focus:outline-none"
                />
                <input
                  type="file"
                  accept=".csv,text/csv"
                  onChange={(e) => setNewFile(e.target.files?.[0] ?? null)}
                  required
                  className="text-xs text-slate-300 file:mr-2 file:rounded file:border-0 file:bg-slate-800 file:px-2.5 file:py-1 file:text-xs file:text-slate-200"
                />
                <button
                  type="submit"
                  disabled={busy || !newName.trim() || !newFile}
                  className="rounded bg-cyan-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
                >
                  Create Official
                </button>
              </form>

              {updatingWatchlistId && updatePreview && (
                <div className="rounded border border-cyan-500/50 bg-slate-950 p-3 text-xs space-y-2">
                  <div className="font-semibold text-cyan-300">
                    CSV Update Preview: +{updatePreview.added.length} added, -{updatePreview.removed.length} removed
                  </div>
                  <div className="flex gap-2">
                    <button
                      type="button"
                      onClick={() => void handleApplyUpdateCsv()}
                      disabled={busy}
                      className="rounded bg-emerald-600 px-3 py-1 font-semibold text-white hover:bg-emerald-500 disabled:opacity-50"
                    >
                      Apply Update
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setUpdatingWatchlistId(null);
                        setUpdateFile(null);
                        setUpdatePreview(null);
                      }}
                      className="rounded border border-slate-600 px-3 py-1 text-slate-300"
                    >
                      Cancel
                    </button>
                  </div>
                </div>
              )}

              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-700 text-slate-400">
                    <tr>
                      <th className="py-2 pr-3">Name</th>
                      <th className="py-2 pr-3">Items</th>
                      <th className="py-2 pr-3">Updated</th>
                      <th className="py-2 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800">
                    {officials.map((wl) => (
                      <tr key={wl.id}>
                        <td className="py-2 pr-3 font-medium text-white">
                          {renamingId === wl.id ? (
                            <div className="flex items-center gap-1.5">
                              <input
                                type="text"
                                value={renameValue}
                                onChange={(e) => setRenameValue(e.target.value)}
                                className="rounded border border-slate-600 bg-slate-950 px-2 py-1 text-xs text-white"
                              />
                              <button
                                type="button"
                                onClick={() => void handleRenameSubmit(wl.id)}
                                className="rounded bg-cyan-600 px-2 py-1 text-[11px] text-white"
                              >
                                Save
                              </button>
                              <button
                                type="button"
                                onClick={() => setRenamingId(null)}
                                className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-300"
                              >
                                Cancel
                              </button>
                            </div>
                          ) : (
                            wl.name
                          )}
                        </td>
                        <td className="py-2 pr-3 text-slate-300">{wl.itemCount}</td>
                        <td className="py-2 pr-3 text-slate-400">
                          {new Date(wl.updatedAt).toLocaleDateString()}
                        </td>
                        <td className="py-2 text-right">
                          <div className="inline-flex flex-wrap items-center justify-end gap-1.5">
                            <button
                              type="button"
                              onClick={() => {
                                setRenamingId(wl.id);
                                setRenameValue(wl.name);
                              }}
                              className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400"
                            >
                              Rename
                            </button>
                            <label className="cursor-pointer rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400">
                              Update CSV
                              <input
                                type="file"
                                accept=".csv,text/csv"
                                className="hidden"
                                onChange={(e) => {
                                  const f = e.target.files?.[0] ?? null;
                                  e.target.value = '';
                                  void handleSelectUpdateCsv(wl.id, f);
                                }}
                              />
                            </label>
                            <button
                              type="button"
                              onClick={() => void handleDeleteOfficial(wl)}
                              disabled={busy}
                              className="rounded border border-red-500/60 px-2 py-1 text-[11px] text-red-300 hover:bg-red-950/50"
                            >
                              Delete
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-300">
                Users ({users.length})
              </h2>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-700 text-slate-400">
                    <tr>
                      <th className="py-2 pr-3">Username</th>
                      <th className="py-2 pr-3">Role</th>
                      <th className="py-2 pr-3">Seen</th>
                      <th className="py-2 pr-3">Watchlists</th>
                      <th className="py-2 pr-3">Created</th>
                      <th className="py-2 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800">
                    {users.map((u) => {
                      const isCurator = u.name === 'AndRolling';
                      const isSelf = u.id === userDetails?.id;
                      return (
                        <tr key={u.id}>
                          <td className="py-2 pr-3 font-medium text-white">
                            {u.name}
                            {isSelf && <span className="ml-1.5 text-[10px] text-cyan-400">(you)</span>}
                          </td>
                          <td className="py-2 pr-3">
                            <span
                              className={
                                u.role === 'ADMIN'
                                  ? 'rounded bg-cyan-950 px-1.5 py-0.5 text-[10px] font-semibold text-cyan-300'
                                  : 'text-slate-400'
                              }
                            >
                              {u.role}
                            </span>
                          </td>
                          <td className="py-2 pr-3 text-slate-300">{u.seenCount}</td>
                          <td className="py-2 pr-3 text-slate-300">{u.ownedWatchlistCount}</td>
                          <td className="py-2 pr-3 text-slate-400">
                            {new Date(u.createdAt).toLocaleDateString()}
                          </td>
                          <td className="py-2 text-right">
                            {resetUserId === u.id ? (
                              <div className="inline-flex items-center gap-1.5">
                                <input
                                  type="password"
                                  value={resetPasswordValue}
                                  onChange={(e) => setResetPasswordValue(e.target.value)}
                                  placeholder="New password (8+ chars)"
                                  className="rounded border border-slate-600 bg-slate-950 px-2 py-1 text-xs text-white"
                                />
                                <button
                                  type="button"
                                  onClick={() => void handleResetPassword(u.id)}
                                  disabled={busy}
                                  className="rounded bg-cyan-600 px-2 py-1 text-[11px] text-white"
                                >
                                  Set
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setResetUserId(null);
                                    setResetPasswordValue('');
                                  }}
                                  className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-300"
                                >
                                  Cancel
                                </button>
                              </div>
                            ) : (
                              <div className="inline-flex flex-wrap items-center justify-end gap-1.5">
                                <button
                                  type="button"
                                  onClick={() => void handleToggleRole(u)}
                                  disabled={busy || isCurator}
                                  className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400 disabled:opacity-40"
                                >
                                  {u.role === 'ADMIN' ? 'Demote' : 'Make Admin'}
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setResetUserId(u.id);
                                    setResetPasswordValue('');
                                  }}
                                  disabled={busy || isCurator}
                                  className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400 disabled:opacity-40"
                                >
                                  Reset PW
                                </button>
                                <button
                                  type="button"
                                  onClick={() => void handleDeleteUser(u)}
                                  disabled={busy || isCurator || isSelf}
                                  className="rounded border border-red-500/60 px-2 py-1 text-[11px] text-red-300 hover:bg-red-950/50 disabled:opacity-40"
                                >
                                  Delete
                                </button>
                              </div>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </section>
          </>
        )}
      </div>
    </div>
  );
}
