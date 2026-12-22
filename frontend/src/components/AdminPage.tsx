import { Suspense, lazy, useCallback, useEffect, useState, type FormEvent } from 'react';
import { ChevronDown, ChevronRight, Tag, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useI18n } from '../i18n';
import { EMPTY_TAG_LINKS, EMPTY_TAGS } from '../utils/constants';
import type {
  AdminOverviewResponse,
  AdminUserResponse,
  UserDetailsResponse,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
  WatchlistUpdatePreviewResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';
import { Modal } from './ui/Modal';
import { WatchlistTagEditor } from './WatchlistTagEditor';

const AdminTelemetryPanel = lazy(() =>
  import('./AdminTelemetryPanel').then((m) => ({ default: m.AdminTelemetryPanel })),
);
const AdminRoomModerationPanel = lazy(() =>
  import('./AdminRoomModerationPanel').then((m) => ({ default: m.AdminRoomModerationPanel })),
);
const AdminCommunityTagsPanel = lazy(() =>
  import('./AdminCommunityTagsPanel').then((m) => ({ default: m.AdminCommunityTagsPanel })),
);

export type AdminTab = 'operations' | 'telemetry';

type AdminPanelKey =
  | 'overview'
  | 'officials'
  | 'curatedTags'
  | 'communityTags'
  | 'users'
  | 'roomModeration';

const ADMIN_PANELS_STORAGE_KEY = 'androlling:admin-panels';

const DEFAULT_OPEN_PANELS: Record<AdminPanelKey, boolean> = {
  overview: false,
  officials: false,
  curatedTags: false,
  communityTags: false,
  users: false,
  roomModeration: false,
};

function loadSavedOpenPanels(): Record<AdminPanelKey, boolean> {
  if (typeof window === 'undefined') {
    return DEFAULT_OPEN_PANELS;
  }
  try {
    const raw = window.localStorage.getItem(ADMIN_PANELS_STORAGE_KEY);
    if (!raw) return DEFAULT_OPEN_PANELS;
    const parsed = JSON.parse(raw) as Partial<Record<AdminPanelKey, unknown>>;
    return {
      overview: typeof parsed.overview === 'boolean' ? parsed.overview : false,
      officials: typeof parsed.officials === 'boolean' ? parsed.officials : false,
      curatedTags: typeof parsed.curatedTags === 'boolean' ? parsed.curatedTags : false,
      communityTags: typeof parsed.communityTags === 'boolean' ? parsed.communityTags : false,
      users: typeof parsed.users === 'boolean' ? parsed.users : false,
      roomModeration: typeof parsed.roomModeration === 'boolean' ? parsed.roomModeration : false,
    };
  } catch {
    return DEFAULT_OPEN_PANELS;
  }
}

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
  const [prevInitialTab, setPrevInitialTab] = useState<AdminTab>(initialTab);
  const [activeTab, setActiveTab] = useState<AdminTab>(initialTab);
  if (prevInitialTab !== initialTab) {
    setPrevInitialTab(initialTab);
    setActiveTab(initialTab);
  }
  const [openPanels, setOpenPanels] = useState<Record<AdminPanelKey, boolean>>(loadSavedOpenPanels);

  const togglePanel = (key: AdminPanelKey) => {
    setOpenPanels((prev) => {
      const next = { ...prev, [key]: !prev[key] };
      try {
        window.localStorage.setItem(ADMIN_PANELS_STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage quota / privacy mode errors
      }
      return next;
    });
  };
  const [overview, setOverview] = useState<AdminOverviewResponse | null>(null);
  const [users, setUsers] = useState<AdminUserResponse[]>([]);
  const [officials, setOfficials] = useState<WatchlistResponse[]>([]);
  const [curatedTags, setCuratedTags] = useState<WatchlistTagResponse[]>([]);
  const [manualLoading, setManualLoading] = useState(false);
  const [initialLoaded, setInitialLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [newName, setNewName] = useState('');
  const [newFile, setNewFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);

  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameValue, setRenameValue] = useState('');
  const [taggingOfficial, setTaggingOfficial] = useState<WatchlistResponse | null>(null);

  const [newCuratedLabel, setNewCuratedLabel] = useState('');
  const [promoteQuery, setPromoteQuery] = useState('');
  const [promoteSuggestions, setPromoteSuggestions] = useState<WatchlistTagResponse[]>([]);
  const debouncedPromoteQuery = useDebouncedValue(promoteQuery, 200);

  const [updatingWatchlistId, setUpdatingWatchlistId] = useState<string | null>(null);
  const [updateFile, setUpdateFile] = useState<File | null>(null);
  const [updatePreview, setUpdatePreview] = useState<WatchlistUpdatePreviewResponse | null>(null);

  const [resetUserId, setResetUserId] = useState<string | null>(null);
  const [resetPasswordValue, setResetPasswordValue] = useState('');

  const isAdmin = userDetails?.role === 'ADMIN';

  const loadAll = useCallback(async () => {
    if (!isAdmin) return;
    setManualLoading(true);
    setError(null);
    try {
      const [ov, us, off, curated] = await Promise.all([
        apiClient.getAdminOverview(),
        apiClient.listAdminUsers(),
        apiClient.listOfficialWatchlistsAdmin(),
        apiClient.listAdminCuratedTags(),
      ]);
      setOverview(ov);
      setUsers(us);
      setOfficials(off);
      setCuratedTags(curated);
      setInitialLoaded(true);
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setManualLoading(false);
    }
  }, [apiClient, isAdmin]);

  const loading = manualLoading || (isAdmin && !initialLoaded);

  const handleTabSelect = (tab: AdminTab) => {
    setActiveTab(tab);
    onTabChange?.(tab);
  };

  useEffect(() => {
    if (!isAdmin) return;
    let active = true;
    void Promise.all([
      apiClient.getAdminOverview(),
      apiClient.listAdminUsers(),
      apiClient.listOfficialWatchlistsAdmin(),
      apiClient.listAdminCuratedTags(),
    ])
      .then(([ov, us, off, curated]) => {
        if (!active) return;
        setOverview(ov);
        setUsers(us);
        setOfficials(off);
        setCuratedTags(curated);
        setError(null);
        setInitialLoaded(true);
      })
      .catch((err: unknown) => {
        if (!active) return;
        setError(getErrorMessage(err));
        setInitialLoaded(true);
      });
    return () => {
      active = false;
    };
  }, [apiClient, isAdmin]);

  useEffect(() => {
    if (!isAdmin || !debouncedPromoteQuery.trim()) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .searchWatchlistTags(debouncedPromoteQuery, 10, controller.signal)
      .then((res) => {
        if (!controller.signal.aborted) {
          setPromoteSuggestions(res.filter((tag) => !tag.curated));
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setPromoteSuggestions(EMPTY_TAGS);
        }
      });
    return () => controller.abort();
  }, [apiClient, debouncedPromoteQuery, isAdmin]);

  const visiblePromoteSuggestions =
    !isAdmin || !debouncedPromoteQuery.trim() ? EMPTY_TAGS : promoteSuggestions;

  const handleSaveOfficialTags = async (
    watchlist: WatchlistResponse,
    nextTags: WatchlistTagResponse[],
    nextLinks: WatchlistTagLinkResponse[],
  ) => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await apiClient.setAdminOfficialWatchlistTags(
        watchlist.id,
        nextTags.map((tag) => tag.slug),
        nextLinks,
      );
      setOfficials((prev) => prev.map((item) => (item.id === updated.id ? updated : item)));
      setTaggingOfficial(null);
      setNotice(`Updated tags for "${updated.name}".`);
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleCreateTag = async (curated: boolean) => {
    const trimmed = newCuratedLabel.trim();
    if (!trimmed) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const created = await apiClient.createAdminTag(trimmed, curated);
      setNewCuratedLabel('');
      setCuratedTags((prev) => {
        const filtered = prev.filter((item) => item.slug !== created.slug);
        if (!created.curated) {
          return filtered;
        }
        return [...filtered, created].sort((a, b) => a.label.localeCompare(b.label));
      });
      setNotice(
        created.curated
          ? `Added curated tag "${created.label}".`
          : `Added searchable tag "${created.label}".`,
      );
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleAddCuratedTag = async (e: FormEvent) => {
    e.preventDefault();
    await handleCreateTag(true);
  };

  const handleSetTagCurated = async (tag: WatchlistTagResponse, curated: boolean) => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await apiClient.setAdminTagCurated(tag.slug, curated);
      if (curated) {
        setCuratedTags((prev) => {
          const filtered = prev.filter((item) => item.slug !== updated.slug);
          return [...filtered, updated].sort((a, b) => a.label.localeCompare(b.label));
        });
        setPromoteSuggestions((prev) => prev.filter((item) => item.slug !== updated.slug));
        setNotice(`Promoted "${updated.label}" to curated tags.`);
      } else {
        setCuratedTags((prev) => prev.filter((item) => item.slug !== updated.slug));
        setNotice(`Removed "${updated.label}" from curated tags.`);
      }
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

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
            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button
                  type="button"
                  aria-expanded={openPanels.overview}
                  onClick={() => togglePanel('overview')}
                  className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
                >
                  {openPanels.overview ? (
                    <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  ) : (
                    <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  )}
                  <span>System Overview</span>
                </button>
                <button
                  type="button"
                  onClick={() => void handleRunSync()}
                  disabled={busy}
                  className="rounded border border-cyan-500/60 bg-slate-800 px-3 py-1 text-xs text-cyan-200 hover:border-cyan-400 disabled:opacity-50"
                >
                  Run Sync Batch
                </button>
              </div>
              {openPanels.overview && (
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
              )}
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button
                  type="button"
                  aria-expanded={openPanels.officials}
                  onClick={() => togglePanel('officials')}
                  className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
                >
                  {openPanels.officials ? (
                    <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  ) : (
                    <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  )}
                  <span>Official Watchlists ({officials.length})</span>
                </button>
                <button
                  type="button"
                  onClick={() => void handleReseed()}
                  disabled={busy}
                  className="rounded border border-slate-600 bg-slate-800 px-3 py-1 text-xs text-slate-200 hover:border-cyan-400 disabled:opacity-50"
                >
                  Re-seed from Repo
                </button>
              </div>

              {openPanels.officials && (
                <>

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

              <div className="scrollbar-none overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-700 text-slate-400">
                    <tr>
                      <th className="py-2 pr-3">Name</th>
                      <th className="py-2 pr-3">Tags</th>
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
                        <td className="py-2 pr-3">
                          {(wl.tags?.length ?? 0) > 0 ? (
                            <div className="flex flex-wrap gap-1">
                              {wl.tags?.map((tag) => (
                                <span
                                  key={tag.slug}
                                  className="rounded border border-[#FF1E8A]/35 bg-[#090118] px-1.5 py-0.5 text-[10px] text-[#FF8DC7]"
                                >
                                  {tag.label}
                                </span>
                              ))}
                            </div>
                          ) : (
                            <span className="text-[11px] text-slate-500">General</span>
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
                              onClick={() => setTaggingOfficial(wl)}
                              disabled={busy}
                              className="inline-flex items-center gap-1 rounded border border-[#FF1E8A]/50 px-2 py-1 text-[11px] text-[#FF8DC7] hover:border-[#FF2A85] hover:text-white disabled:opacity-50"
                            >
                              <Tag className="h-3 w-3" aria-hidden="true" />
                              Tags
                            </button>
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
                </>
              )}
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <button
                    type="button"
                    aria-expanded={openPanels.curatedTags}
                    onClick={() => togglePanel('curatedTags')}
                    className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
                  >
                    {openPanels.curatedTags ? (
                      <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                    ) : (
                      <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                    )}
                    <span>Curated Tags ({curatedTags.length})</span>
                  </button>
                  {openPanels.curatedTags && (
                    <p className="mt-0.5 text-xs text-slate-400">
                      Shown by default in the watchlist tag picker before searching.
                    </p>
                  )}
                </div>
              </div>

              {openPanels.curatedTags && (
                <>

              <div className="flex flex-wrap gap-1.5">
                {curatedTags.length === 0 ? (
                  <span className="text-xs text-slate-500">No curated tags yet.</span>
                ) : (
                  curatedTags.map((tag) => (
                    <span
                      key={tag.slug}
                      className="inline-flex items-center gap-1 rounded border border-[#FF1E8A]/40 bg-[#090118] px-2 py-1 text-xs lowercase text-[#FF8DC7]"
                    >
                      {tag.label}
                      <button
                        type="button"
                        onClick={() => void handleSetTagCurated(tag, false)}
                        disabled={busy}
                        aria-label={`Remove ${tag.label} from curated tags`}
                        className="text-pink-300/70 hover:text-white disabled:opacity-50"
                      >
                        <X className="h-3 w-3" />
                      </button>
                    </span>
                  ))
                )}
              </div>

              <div className="grid gap-3 border-t border-slate-800 pt-3 sm:grid-cols-2">
                <form onSubmit={handleAddCuratedTag} className="flex flex-wrap items-center gap-2">
                  <input
                    type="text"
                    value={newCuratedLabel}
                    onChange={(e) => setNewCuratedLabel(e.target.value)}
                    placeholder="New tag label (e.g. Cyberpunk)"
                    maxLength={64}
                    className="min-w-0 flex-1 rounded border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs text-white focus:border-cyan-400 focus:outline-none"
                  />
                  <button
                    type="submit"
                    disabled={busy || !newCuratedLabel.trim()}
                    className="rounded bg-cyan-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
                  >
                    Add Curated
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleCreateTag(false)}
                    disabled={busy || !newCuratedLabel.trim()}
                    className="rounded border border-slate-600 bg-slate-950 px-3 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-400 hover:text-white disabled:opacity-50"
                  >
                    Add Normal
                  </button>
                </form>

                <div className="space-y-1.5">
                  <input
                    type="text"
                    value={promoteQuery}
                    onChange={(e) => setPromoteQuery(e.target.value)}
                    placeholder="Search existing tags to promote..."
                    className="w-full rounded border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs text-white focus:border-cyan-400 focus:outline-none"
                  />
                  {visiblePromoteSuggestions.length > 0 && (
                    <div className="flex flex-wrap gap-1">
                      {visiblePromoteSuggestions.map((tag) => (
                        <button
                          key={tag.slug}
                          type="button"
                          disabled={busy}
                          onClick={() => void handleSetTagCurated(tag, true)}
                          className="rounded border border-cyan-500/40 bg-slate-950 px-2 py-0.5 text-[11px] text-cyan-200 hover:border-cyan-400 hover:text-white disabled:opacity-50"
                        >
                          + Promote {tag.label}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              </div>
                </>
              )}
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <button
                type="button"
                aria-expanded={openPanels.users}
                onClick={() => togglePanel('users')}
                className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
              >
                {openPanels.users ? (
                  <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                ) : (
                  <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                )}
                <span>Users ({users.length})</span>
              </button>
              {openPanels.users && (
                <div className="scrollbar-none overflow-x-auto">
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
              )}
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button
                  type="button"
                  aria-expanded={openPanels.roomModeration}
                  onClick={() => togglePanel('roomModeration')}
                  className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
                >
                  {openPanels.roomModeration ? (
                    <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  ) : (
                    <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  )}
                  <span>{t('admin.roomModerationHeading')}</span>
                </button>
              </div>
              {openPanels.roomModeration && (
                <Suspense
                  fallback={
                    <p className="py-3 text-xs text-slate-400">Loading moderation panel...</p>
                  }
                >
                  <AdminRoomModerationPanel
                    apiClient={apiClient}
                    onNotice={setNotice}
                    onError={setError}
                  />
                </Suspense>
              )}
            </section>

            <section className="space-y-3 rounded border border-slate-700 bg-slate-900/50 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button
                  type="button"
                  aria-expanded={openPanels.communityTags}
                  onClick={() => togglePanel('communityTags')}
                  className="inline-flex items-center gap-1.5 text-left text-sm font-semibold uppercase tracking-wider text-slate-300 hover:text-white"
                >
                  {openPanels.communityTags ? (
                    <ChevronDown className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  ) : (
                    <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  )}
                  <span>{t('admin.communityTagsHeading')}</span>
                </button>
              </div>
              {openPanels.communityTags && (
                <Suspense
                  fallback={
                    <p className="py-3 text-xs text-slate-400">
                      Loading community tags panel...
                    </p>
                  }
                >
                  <AdminCommunityTagsPanel
                    apiClient={apiClient}
                    onNotice={setNotice}
                    onError={setError}
                  />
                </Suspense>
              )}
            </section>
          </>
        )}
      </div>

      {taggingOfficial && (
        <Modal
          titleId="admin-official-tags-title"
          onClose={() => !busy && setTaggingOfficial(null)}
          closeDisabled={busy}
          panelClassName="neo-panel-pink max-w-lg"
        >
          <div className="space-y-3 p-5">
            <div className="flex items-center justify-between gap-2">
              <div>
                <h2 id="admin-official-tags-title" className="text-base font-bold text-white">
                  Edit Official Watchlist Tags
                </h2>
                <p className="text-xs text-pink-200/75">{taggingOfficial.name}</p>
              </div>
              <button
                type="button"
                onClick={() => setTaggingOfficial(null)}
                disabled={busy}
                aria-label="Close"
                className="rounded border border-pink-500/40 p-1 text-pink-200 hover:text-white disabled:opacity-50"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <WatchlistTagEditor
              key={taggingOfficial.id}
              initialTags={taggingOfficial.tags ?? EMPTY_TAGS}
              initialTagLinks={taggingOfficial.tagLinks ?? EMPTY_TAG_LINKS}
              onSave={(nextTags, nextLinks) =>
                handleSaveOfficialTags(taggingOfficial, nextTags, nextLinks)
              }
              onCancel={() => setTaggingOfficial(null)}
              saving={busy}
              saveLabel={t('library.saveTags')}
              apiClient={apiClient}
            />
          </div>
        </Modal>
      )}
    </div>
  );
}
