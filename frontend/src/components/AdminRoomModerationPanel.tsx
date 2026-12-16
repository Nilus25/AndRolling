import { useCallback, useEffect, useState } from 'react';
import type { ApiClient } from '../api/client';
import type {
  AdminModerationCommentResponse,
  AdminModerationSuggestionResponse,
  SuggestionResolutionAction,
  SuggestionStatus,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';

interface AdminRoomModerationPanelProps {
  apiClient: ApiClient;
  onNotice: (msg: string | null) => void;
  onError: (msg: string | null) => void;
}

export function AdminRoomModerationPanel({
  apiClient,
  onNotice,
  onError,
}: AdminRoomModerationPanelProps) {
  const [subTab, setSubTab] = useState<'suggestions' | 'comments'>('suggestions');
  const [statusFilter, setStatusFilter] = useState<SuggestionStatus | 'ALL'>('PENDING');
  const [suggestions, setSuggestions] = useState<AdminModerationSuggestionResponse[]>([]);
  const [comments, setComments] = useState<AdminModerationCommentResponse[]>([]);
  const [settledFilter, setSettledFilter] = useState<string | null>(null);
  const [manualLoading, setManualLoading] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);

  const loading = manualLoading || settledFilter !== statusFilter;

  const loadQueue = useCallback(async () => {
    setManualLoading(true);
    try {
      const res = await apiClient.listAdminRoomModeration({
        status: statusFilter,
        limit: 50,
        offset: 0,
      });
      setSuggestions(res.suggestions);
      setComments(res.comments);
      setSettledFilter(statusFilter);
    } catch (err: unknown) {
      onError(getErrorMessage(err));
      setSettledFilter(statusFilter);
    } finally {
      setManualLoading(false);
    }
  }, [apiClient, onError, statusFilter]);

  useEffect(() => {
    const controller = new AbortController();
    apiClient
      .listAdminRoomModeration(
        {
          status: statusFilter,
          limit: 50,
          offset: 0,
        },
        controller.signal,
      )
      .then((res) => {
        if (controller.signal.aborted) return;
        setSuggestions(res.suggestions);
        setComments(res.comments);
        setSettledFilter(statusFilter);
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return;
        onError(getErrorMessage(err));
        setSettledFilter(statusFilter);
      });
    return () => controller.abort();
  }, [apiClient, onError, statusFilter]);

  const handleResolveOfficial = async (
    item: AdminModerationSuggestionResponse,
    action: SuggestionResolutionAction,
  ) => {
    setBusyId(item.id);
    onError(null);
    onNotice(null);
    try {
      await apiClient.moderateAdminOfficialSuggestion(item.id, action);
      onNotice(
        `${action === 'ACCEPT' ? 'Accepted' : action === 'DISMISS' ? 'Dismissed' : 'Reopened'} suggestion "${item.mediaTitle}".`,
      );
      await loadQueue();
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const handleDeleteSuggestion = async (item: AdminModerationSuggestionResponse) => {
    if (!window.confirm(`Delete suggestion "${item.mediaTitle}" on "${item.watchlistName}"?`)) {
      return;
    }
    setBusyId(item.id);
    onError(null);
    onNotice(null);
    try {
      await apiClient.deleteAdminRoomSuggestion(item.id);
      setSuggestions((prev) => prev.filter((s) => s.id !== item.id));
      onNotice(`Deleted suggestion "${item.mediaTitle}".`);
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const handleDeleteComment = async (item: AdminModerationCommentResponse) => {
    if (!window.confirm(`Delete comment by ${item.authorName} on "${item.watchlistName}"?`)) {
      return;
    }
    setBusyId(item.id);
    onError(null);
    onNotice(null);
    try {
      await apiClient.deleteAdminRoomComment(item.id);
      setComments((prev) => prev.filter((c) => c.id !== item.id));
      onNotice(`Deleted room comment by ${item.authorName}.`);
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setSubTab('suggestions')}
            className={`rounded px-2.5 py-1 text-xs font-semibold transition ${
              subTab === 'suggestions'
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
            }`}
          >
            Suggestions ({suggestions.length})
          </button>
          <button
            type="button"
            onClick={() => setSubTab('comments')}
            className={`rounded px-2.5 py-1 text-xs font-semibold transition ${
              subTab === 'comments'
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
            }`}
          >
            Comments ({comments.length})
          </button>
        </div>

        <div className="flex items-center gap-2">
          {subTab === 'suggestions' && (
            <select
              aria-label="Filter suggestions by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as SuggestionStatus | 'ALL')}
              className="rounded border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-slate-200"
            >
              <option value="PENDING">Pending</option>
              <option value="ALL">All</option>
              <option value="ACCEPTED">Accepted</option>
              <option value="DISMISSED">Dismissed</option>
            </select>
          )}
          <button
            type="button"
            onClick={() => void loadQueue()}
            disabled={loading}
            className="rounded border border-slate-600 bg-slate-800 px-2.5 py-1 text-xs text-slate-200 hover:border-cyan-400 disabled:opacity-50"
          >
            Refresh
          </button>
        </div>
      </div>

      {loading ? (
        <p className="py-4 text-xs text-slate-400">Loading room moderation queue...</p>
      ) : subTab === 'suggestions' ? (
        suggestions.length === 0 ? (
          <p className="py-4 text-xs text-slate-400">No suggestions match this filter.</p>
        ) : (
          <div className="scrollbar-none overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-700 text-slate-400">
                <tr>
                  <th className="py-2 pr-3">Title</th>
                  <th className="py-2 pr-3">Watchlist</th>
                  <th className="py-2 pr-3">Author</th>
                  <th className="py-2 pr-3">Votes / Status</th>
                  <th className="py-2 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800">
                {suggestions.map((item) => (
                  <tr key={item.id}>
                    <td className="py-2 pr-3">
                      <div className="font-medium text-white">
                        {item.mediaTitle}
                        {item.mediaReleaseYear ? ` (${item.mediaReleaseYear})` : ''}
                      </div>
                      {item.note && (
                        <p className="mt-0.5 max-w-xs truncate text-[11px] text-slate-400">
                          {item.note}
                        </p>
                      )}
                    </td>
                    <td className="py-2 pr-3 text-slate-300">
                      <div>{item.watchlistName}</div>
                      <div className="text-[10px] text-slate-500">
                        {item.officialWatchlist ? 'Official' : item.watchlistVisibility} ·{' '}
                        {item.watchlistOwnerName}
                      </div>
                    </td>
                    <td className="py-2 pr-3 text-slate-300">{item.authorName}</td>
                    <td className="py-2 pr-3 text-slate-300">
                      <span className="font-mono font-semibold text-cyan-300">
                        +{item.voteCount}
                      </span>{' '}
                      <span className="text-[11px] text-slate-400">{item.status}</span>
                    </td>
                    <td className="py-2 text-right">
                      <div className="inline-flex flex-wrap items-center justify-end gap-1.5">
                        {item.officialWatchlist && item.status === 'PENDING' && (
                          <>
                            <button
                              type="button"
                              disabled={busyId === item.id}
                              onClick={() => void handleResolveOfficial(item, 'ACCEPT')}
                              className="rounded border border-emerald-500/60 px-2 py-1 text-[11px] text-emerald-300 hover:bg-emerald-950/50 disabled:opacity-50"
                            >
                              Accept
                            </button>
                            <button
                              type="button"
                              disabled={busyId === item.id}
                              onClick={() => void handleResolveOfficial(item, 'DISMISS')}
                              className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400 disabled:opacity-50"
                            >
                              Dismiss
                            </button>
                          </>
                        )}
                        <button
                          type="button"
                          disabled={busyId === item.id}
                          onClick={() => void handleDeleteSuggestion(item)}
                          className="rounded border border-red-500/60 px-2 py-1 text-[11px] text-red-300 hover:bg-red-950/50 disabled:opacity-50"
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
        )
      ) : comments.length === 0 ? (
        <p className="py-4 text-xs text-slate-400">No room comments found.</p>
      ) : (
        <div className="scrollbar-none overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-700 text-slate-400">
              <tr>
                <th className="py-2 pr-3">Comment</th>
                <th className="py-2 pr-3">Watchlist</th>
                <th className="py-2 pr-3">Author</th>
                <th className="py-2 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800">
              {comments.map((item) => (
                <tr key={item.id}>
                  <td className="py-2 pr-3 max-w-sm whitespace-pre-wrap break-words text-slate-200">
                    {item.body}
                  </td>
                  <td className="py-2 pr-3 text-slate-300">
                    <div>{item.watchlistName}</div>
                    <div className="text-[10px] text-slate-500">
                      {item.officialWatchlist ? 'Official' : item.watchlistVisibility} ·{' '}
                      {item.watchlistOwnerName}
                    </div>
                  </td>
                  <td className="py-2 pr-3 text-slate-300">{item.authorName}</td>
                  <td className="py-2 text-right">
                    <button
                      type="button"
                      disabled={busyId === item.id}
                      onClick={() => void handleDeleteComment(item)}
                      className="rounded border border-red-500/60 px-2 py-1 text-[11px] text-red-300 hover:bg-red-950/50 disabled:opacity-50"
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
