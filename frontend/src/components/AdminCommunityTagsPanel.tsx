import { useCallback, useEffect, useState } from 'react';
import type { ApiClient } from '../api/client';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import type {
  AdminCommunityTagResponse,
  AdminTagSourceFilter,
  AdminTagStatusFilter,
  AdminTitleTagAssignmentResponse,
  CommunityTagOptionResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';

interface AdminCommunityTagsPanelProps {
  apiClient: ApiClient;
  onNotice: (msg: string | null) => void;
  onError: (msg: string | null) => void;
}

export function AdminCommunityTagsPanel({
  apiClient,
  onNotice,
  onError,
}: AdminCommunityTagsPanelProps) {
  const [subTab, setSubTab] = useState<'tags' | 'assignments'>('tags');
  const [sourceFilter, setSourceFilter] = useState<AdminTagSourceFilter>('USER');
  const [statusFilter, setStatusFilter] = useState<AdminTagStatusFilter>('ALL');
  const [query, setQuery] = useState('');
  const debouncedQuery = useDebouncedValue(query, 200);

  const [tags, setTags] = useState<AdminCommunityTagResponse[]>([]);
  const [totalTags, setTotalTags] = useState(0);
  const [assignments, setAssignments] = useState<AdminTitleTagAssignmentResponse[]>([]);
  const [totalAssignments, setTotalAssignments] = useState(0);
  const [settledKey, setSettledKey] = useState<string | null>(null);
  const [manualLoading, setManualLoading] = useState(false);
  const [busyKey, setBusyKey] = useState<string | null>(null);

  const [mergingSlug, setMergingSlug] = useState<string | null>(null);
  const [mergeTargetQuery, setMergeTargetQuery] = useState('');
  const debouncedMergeTarget = useDebouncedValue(mergeTargetQuery, 200);
  const [mergeSuggestions, setMergeSuggestions] = useState<CommunityTagOptionResponse[]>([]);

  const filterKey = `${sourceFilter}:${statusFilter}:${debouncedQuery.trim()}`;
  const loading = manualLoading || settledKey !== filterKey;

  const loadQueue = useCallback(async () => {
    setManualLoading(true);
    try {
      const res = await apiClient.listAdminCommunityTags({
        source: sourceFilter,
        status: statusFilter,
        q: debouncedQuery.trim() || undefined,
        limit: 50,
        offset: 0,
      });
      setTags(res.tags);
      setTotalTags(res.totalTags);
      setAssignments(res.assignments);
      setTotalAssignments(res.totalAssignments);
      setSettledKey(filterKey);
    } catch (err: unknown) {
      onError(getErrorMessage(err));
      setSettledKey(filterKey);
    } finally {
      setManualLoading(false);
    }
  }, [apiClient, debouncedQuery, filterKey, onError, sourceFilter, statusFilter]);

  useEffect(() => {
    const controller = new AbortController();
    apiClient
      .listAdminCommunityTags(
        {
          source: sourceFilter,
          status: statusFilter,
          q: debouncedQuery.trim() || undefined,
          limit: 50,
          offset: 0,
        },
        controller.signal,
      )
      .then((res) => {
        if (controller.signal.aborted) return;
        setTags(res.tags);
        setTotalTags(res.totalTags);
        setAssignments(res.assignments);
        setTotalAssignments(res.totalAssignments);
        setSettledKey(filterKey);
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return;
        onError(getErrorMessage(err));
        setSettledKey(filterKey);
      });
    return () => controller.abort();
  }, [apiClient, debouncedQuery, filterKey, onError, sourceFilter, statusFilter]);

  useEffect(() => {
    if (!mergingSlug || !debouncedMergeTarget.trim()) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .searchCommunityTags(debouncedMergeTarget.trim(), 8, controller.signal)
      .then((res) => {
        if (!controller.signal.aborted) {
          setMergeSuggestions(res.filter((opt) => opt.slug !== mergingSlug));
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setMergeSuggestions([]);
        }
      });
    return () => controller.abort();
  }, [apiClient, debouncedMergeTarget, mergingSlug]);

  const visibleMergeSuggestions =
    !mergingSlug || !debouncedMergeTarget.trim() ? [] : mergeSuggestions;

  const handleToggleBlocked = async (tag: AdminCommunityTagResponse) => {
    setBusyKey(`block:${tag.slug}`);
    onError(null);
    onNotice(null);
    try {
      await apiClient.setAdminTagBlocked(tag.slug, !tag.blocked);
      onNotice(
        tag.blocked
          ? `Unblocked tag "${tag.label}" (${tag.slug}).`
          : `Blocked tag "${tag.label}" (${tag.slug}) globally.`,
      );
      await loadQueue();
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyKey(null);
    }
  };

  const handleDeleteTag = async (tag: AdminCommunityTagResponse) => {
    if (
      !window.confirm(
        `Permanently delete tag "${tag.label}" (${tag.slug}) across all titles and watchlists?`,
      )
    ) {
      return;
    }
    setBusyKey(`delete:${tag.slug}`);
    onError(null);
    onNotice(null);
    try {
      await apiClient.deleteAdminCommunityTag(tag.slug);
      onNotice(`Deleted tag "${tag.label}" (${tag.slug}).`);
      await loadQueue();
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyKey(null);
    }
  };

  const handleMergeTag = async (sourceSlug: string, targetSlug: string) => {
    const cleanTarget = targetSlug.trim().toLowerCase();
    if (!cleanTarget || cleanTarget === sourceSlug) {
      return;
    }
    if (
      !window.confirm(
        `Merge "${sourceSlug}" into "${cleanTarget}"? All votes and title links will move to "${cleanTarget}" and "${sourceSlug}" will be removed.`,
      )
    ) {
      return;
    }
    setBusyKey(`merge:${sourceSlug}`);
    onError(null);
    onNotice(null);
    try {
      const result = await apiClient.mergeAdminCommunityTags(sourceSlug, cleanTarget);
      setMergingSlug(null);
      setMergeTargetQuery('');
      setMergeSuggestions([]);
      onNotice(
        `Merged "${result.sourceSlug}" into "${result.targetSlug}" (${result.movedTitleLinks} titles, ${result.movedVotes} votes).`,
      );
      await loadQueue();
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyKey(null);
    }
  };

  const handleUnlinkAssignment = async (item: AdminTitleTagAssignmentResponse) => {
    if (!window.confirm(`Unlink tag "${item.tagLabel}" from "${item.mediaTitle}"?`)) {
      return;
    }
    const key = `unlink:${item.mediaId}:${item.tagSlug}`;
    setBusyKey(key);
    onError(null);
    onNotice(null);
    try {
      await apiClient.unlinkAdminTitleTag(item.mediaId, item.tagSlug);
      setAssignments((prev) =>
        prev.filter((a) => !(a.mediaId === item.mediaId && a.tagSlug === item.tagSlug)),
      );
      setTotalAssignments((prev) => Math.max(0, prev - 1));
      onNotice(`Unlinked "${item.tagLabel}" from "${item.mediaTitle}".`);
    } catch (err: unknown) {
      onError(getErrorMessage(err));
    } finally {
      setBusyKey(null);
    }
  };

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setSubTab('tags')}
            className={`rounded px-2.5 py-1 text-xs font-semibold transition ${
              subTab === 'tags'
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
            }`}
          >
            Tags ({totalTags})
          </button>
          <button
            type="button"
            onClick={() => setSubTab('assignments')}
            className={`rounded px-2.5 py-1 text-xs font-semibold transition ${
              subTab === 'assignments'
                ? 'bg-cyan-500 text-slate-950'
                : 'border border-slate-700 bg-slate-900 text-slate-300 hover:text-white'
            }`}
          >
            Title links ({totalAssignments})
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter slug, label, or title..."
            aria-label="Filter community tags"
            className="rounded border border-slate-700 bg-slate-950 px-2.5 py-1 text-xs text-white focus:border-cyan-400 focus:outline-none"
          />
          <select
            aria-label="Filter tags by source"
            value={sourceFilter}
            onChange={(e) => setSourceFilter(e.target.value as AdminTagSourceFilter)}
            className="rounded border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-slate-200"
          >
            <option value="USER">User tags</option>
            <option value="SYSTEM">System tags</option>
            <option value="ALL">All sources</option>
          </select>
          <select
            aria-label="Filter tags by status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as AdminTagStatusFilter)}
            className="rounded border border-slate-700 bg-slate-950 px-2 py-1 text-xs text-slate-200"
          >
            <option value="ALL">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="NEGATIVE">Negative score</option>
            <option value="BLOCKED">Blocked</option>
          </select>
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
        <p className="py-4 text-xs text-slate-400">Loading community tags moderation queue...</p>
      ) : subTab === 'tags' ? (
        tags.length === 0 ? (
          <p className="py-4 text-xs text-slate-400">No tags match this filter.</p>
        ) : (
          <div className="scrollbar-none overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-700 text-slate-400">
                <tr>
                  <th className="py-2 pr-3">Tag</th>
                  <th className="py-2 pr-3">Source</th>
                  <th className="py-2 pr-3">Titles / Score</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800">
                {tags.map((tag) => {
                  const isBusy = busyKey !== null;
                  const isMerging = mergingSlug === tag.slug;
                  return (
                    <tr key={tag.slug}>
                      <td className="py-2 pr-3">
                        <div className="font-medium text-white">{tag.label}</div>
                        <div className="font-mono text-[10px] text-slate-400">
                          {tag.slug}
                          {tag.createdByUsername ? ` · by ${tag.createdByUsername}` : ''}
                        </div>
                      </td>
                      <td className="py-2 pr-3 text-slate-300">
                        <span>{tag.source}</span>
                        {tag.curated && (
                          <span className="ml-1.5 rounded bg-pink-950 px-1.5 py-0.5 text-[10px] text-pink-300">
                            Curated
                          </span>
                        )}
                      </td>
                      <td className="py-2 pr-3 text-slate-300">
                        <div>
                          {tag.titleCount} titles · score{' '}
                          <span
                            className={`font-mono font-semibold ${
                              tag.totalVoteScore < 0
                                ? 'text-red-400'
                                : tag.totalVoteScore > 0
                                  ? 'text-emerald-300'
                                  : 'text-slate-300'
                            }`}
                          >
                            {tag.totalVoteScore}
                          </span>
                        </div>
                        {tag.negativeTitleCount > 0 && (
                          <div className="text-[10px] text-red-400">
                            {tag.negativeTitleCount} downvoted titles
                          </div>
                        )}
                      </td>
                      <td className="py-2 pr-3">
                        {tag.blocked ? (
                          <span className="rounded bg-red-950 px-1.5 py-0.5 text-[10px] font-semibold text-red-300">
                            BLOCKED
                          </span>
                        ) : (
                          <span className="text-[11px] text-slate-400">Active</span>
                        )}
                      </td>
                      <td className="py-2 text-right">
                        {isMerging ? (
                          <div className="inline-flex flex-col items-end gap-1">
                            <div className="inline-flex items-center gap-1.5">
                              <input
                                type="text"
                                value={mergeTargetQuery}
                                onChange={(e) => setMergeTargetQuery(e.target.value)}
                                placeholder="Target tag slug..."
                                aria-label={`Merge ${tag.slug} into target slug`}
                                className="w-40 rounded border border-slate-600 bg-slate-950 px-2 py-1 text-xs text-white"
                              />
                              <button
                                type="button"
                                disabled={isBusy || !mergeTargetQuery.trim()}
                                onClick={() => void handleMergeTag(tag.slug, mergeTargetQuery)}
                                className="rounded bg-cyan-600 px-2 py-1 text-[11px] font-semibold text-white disabled:opacity-40"
                              >
                                Confirm
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setMergingSlug(null);
                                  setMergeTargetQuery('');
                                  setMergeSuggestions([]);
                                }}
                                className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-300"
                              >
                                Cancel
                              </button>
                            </div>
                            {visibleMergeSuggestions.length > 0 && (
                              <div className="flex max-w-xs flex-wrap justify-end gap-1">
                                {visibleMergeSuggestions.map((opt) => (
                                  <button
                                    key={opt.slug}
                                    type="button"
                                    onClick={() => setMergeTargetQuery(opt.slug)}
                                    className="rounded border border-cyan-500/40 bg-slate-950 px-1.5 py-0.5 text-[10px] text-cyan-200 hover:border-cyan-400"
                                  >
                                    {opt.slug}
                                  </button>
                                ))}
                              </div>
                            )}
                          </div>
                        ) : (
                          <div className="inline-flex flex-wrap items-center justify-end gap-1.5">
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => void handleToggleBlocked(tag)}
                              className={`rounded border px-2 py-1 text-[11px] disabled:opacity-40 ${
                                tag.blocked
                                  ? 'border-emerald-500/60 text-emerald-300 hover:bg-emerald-950/50'
                                  : 'border-amber-500/60 text-amber-300 hover:bg-amber-950/50'
                              }`}
                            >
                              {tag.blocked ? 'Unblock' : 'Block'}
                            </button>
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => {
                                setMergingSlug(tag.slug);
                                setMergeTargetQuery('');
                                setMergeSuggestions([]);
                              }}
                              className="rounded border border-slate-600 px-2 py-1 text-[11px] text-slate-200 hover:border-cyan-400 disabled:opacity-40"
                            >
                              Merge
                            </button>
                            <button
                              type="button"
                              disabled={isBusy || tag.curated}
                              title={
                                tag.curated
                                  ? 'Remove from curated tags first before deleting'
                                  : `Delete ${tag.slug}`
                              }
                              onClick={() => void handleDeleteTag(tag)}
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
        )
      ) : assignments.length === 0 ? (
        <p className="py-4 text-xs text-slate-400">No title tag links match this filter.</p>
      ) : (
        <div className="scrollbar-none overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-700 text-slate-400">
              <tr>
                <th className="py-2 pr-3">Title</th>
                <th className="py-2 pr-3">Tag</th>
                <th className="py-2 pr-3">Added by</th>
                <th className="py-2 pr-3">Score</th>
                <th className="py-2 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800">
              {assignments.map((item) => {
                const rowKey = `${item.mediaId}:${item.tagSlug}`;
                return (
                  <tr key={rowKey}>
                    <td className="py-2 pr-3 font-medium text-white">
                      {item.mediaTitle}
                      {item.mediaReleaseYear ? ` (${item.mediaReleaseYear})` : ''}
                    </td>
                    <td className="py-2 pr-3 text-slate-300">
                      <div>{item.tagLabel}</div>
                      <div className="font-mono text-[10px] text-slate-500">{item.tagSlug}</div>
                    </td>
                    <td className="py-2 pr-3 text-slate-400">{item.addedBy}</td>
                    <td className="py-2 pr-3">
                      <span
                        className={`font-mono font-semibold ${
                          item.voteScore < 0
                            ? 'text-red-400'
                            : item.voteScore > 0
                              ? 'text-emerald-300'
                              : 'text-slate-300'
                        }`}
                      >
                        {item.voteScore}
                      </span>
                    </td>
                    <td className="py-2 text-right">
                      <button
                        type="button"
                        disabled={busyKey !== null}
                        onClick={() => void handleUnlinkAssignment(item)}
                        className="rounded border border-red-500/60 px-2 py-1 text-[11px] text-red-300 hover:bg-red-950/50 disabled:opacity-40"
                      >
                        Unlink
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
