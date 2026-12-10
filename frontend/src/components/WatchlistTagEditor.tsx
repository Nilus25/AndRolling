import { useEffect, useRef, useState, type ReactNode } from 'react';
import { CornerDownRight, FolderTree, Unlink, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useI18n } from '../i18n';
import type { WatchlistTagLinkResponse, WatchlistTagResponse } from '../types/api';

const TAG_PAGE_SIZE = 24;

function wouldCreateTagCycle(
  parentSlug: string,
  childSlug: string,
  links: WatchlistTagLinkResponse[],
): boolean {
  if (parentSlug === childSlug) return true;
  const childrenByParent = new Map<string, string[]>();
  for (const link of links) {
    const existing = childrenByParent.get(link.parentSlug) ?? [];
    existing.push(link.childSlug);
    childrenByParent.set(link.parentSlug, existing);
  }
  const visited = new Set<string>();
  const queue = [childSlug];
  while (queue.length > 0) {
    const current = queue.shift();
    if (!current || visited.has(current)) continue;
    if (current === parentSlug) return true;
    visited.add(current);
    for (const next of childrenByParent.get(current) ?? []) {
      queue.push(next);
    }
  }
  return false;
}

interface WatchlistTagEditorProps {
  initialTags: WatchlistTagResponse[];
  initialTagLinks: WatchlistTagLinkResponse[];
  onSave: (
    tags: WatchlistTagResponse[],
    tagLinks: WatchlistTagLinkResponse[],
  ) => Promise<boolean | void>;
  onCancel: () => void;
  saving?: boolean;
  saveLabel?: string;
  apiClient?: ApiClient;
}

export function WatchlistTagEditor({
  initialTags,
  initialTagLinks,
  onSave,
  onCancel,
  saving = false,
  saveLabel,
  apiClient = api,
}: WatchlistTagEditorProps) {
  const { t } = useI18n();
  const [tagDrafts, setTagDrafts] = useState<WatchlistTagResponse[]>(initialTags);
  const [tagLinkDrafts, setTagLinkDrafts] = useState<WatchlistTagLinkResponse[]>(initialTagLinks);
  const [tagSearchQuery, setTagSearchQuery] = useState('');
  const [tagSuggestions, setTagSuggestions] = useState<WatchlistTagResponse[]>([]);
  const [visibleCount, setVisibleCount] = useState(TAG_PAGE_SIZE);
  const debouncedTagQuery = useDebouncedValue(tagSearchQuery, 200);
  const pickerScrollRef = useRef<HTMLDivElement | null>(null);
  const pickerSentinelRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    const limit = debouncedTagQuery.trim() ? 40 : 200;
    apiClient
      .searchWatchlistTags(debouncedTagQuery, limit, controller.signal)
      .then((res) => {
        if (!controller.signal.aborted) {
          setTagSuggestions(res);
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setTagSuggestions([]);
        }
      });
    return () => controller.abort();
  }, [apiClient, debouncedTagQuery]);

  const addDraftTag = (tag: WatchlistTagResponse) => {
    if (tagDrafts.some((existing) => existing.slug === tag.slug) || tagDrafts.length >= 10) {
      return;
    }
    setTagDrafts((prev) => [...prev, tag]);
  };

  const removeDraftTag = (slug: string) => {
    setTagDrafts((prev) => prev.filter((item) => item.slug !== slug));
    setTagLinkDrafts((prev) =>
      prev.filter((link) => link.parentSlug !== slug && link.childSlug !== slug),
    );
  };

  const addDraftTagParent = (parentSlug: string, childSlug: string) => {
    if (!parentSlug || wouldCreateTagCycle(parentSlug, childSlug, tagLinkDrafts)) {
      return;
    }
    setTagLinkDrafts((prev) => {
      if (prev.some((l) => l.parentSlug === parentSlug && l.childSlug === childSlug)) {
        return prev;
      }
      return [...prev, { parentSlug, childSlug }];
    });
  };

  const removeDraftTagParent = (parentSlug: string, childSlug: string) => {
    setTagLinkDrafts((prev) =>
      prev.filter((l) => !(l.parentSlug === parentSlug && l.childSlug === childSlug)),
    );
  };

  const draftBySlug = new Map(tagDrafts.map((tag) => [tag.slug, tag]));
  const rootTags = tagDrafts.filter(
    (tag) => !tagLinkDrafts.some((link) => link.childSlug === tag.slug && draftBySlug.has(link.parentSlug)),
  );

  const renderTreeNode = (
    tag: WatchlistTagResponse,
    parentTag: WatchlistTagResponse | null,
    ancestors: Set<string>,
  ): ReactNode => {
    const currentParents = tagLinkDrafts.filter((l) => l.childSlug === tag.slug);
    const eligibleParents = tagDrafts.filter(
      (candidate) =>
        candidate.slug !== tag.slug &&
        !currentParents.some((p) => p.parentSlug === candidate.slug) &&
        !wouldCreateTagCycle(candidate.slug, tag.slug, tagLinkDrafts),
    );
    const childTags = tagLinkDrafts
      .filter((l) => l.parentSlug === tag.slug)
      .map((l) => draftBySlug.get(l.childSlug))
      .filter((child): child is WatchlistTagResponse => Boolean(child && !ancestors.has(child.slug)));

    const nextAncestors = new Set(ancestors);
    nextAncestors.add(tag.slug);

    return (
      <div key={`${parentTag?.slug ?? 'root'}->${tag.slug}`} className="space-y-1">
        <div className="flex flex-wrap items-center gap-2 rounded border border-[#FF1E8A]/25 bg-[#14062B]/70 px-2.5 py-2 sm:gap-1.5 sm:px-2 sm:py-1">
          <FolderTree className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8] sm:h-3 sm:w-3" aria-hidden="true" />
          <span className="inline-flex items-center gap-1.5 rounded bg-[#FF1E8A]/20 px-2 py-1 text-xs font-semibold lowercase text-[#FF8DC7] sm:gap-1 sm:px-1.5 sm:py-0.5 sm:text-[10px]">
            {tag.label}
            <button
              type="button"
              onClick={() => removeDraftTag(tag.slug)}
              aria-label={`Remove ${tag.label}`}
              title={`Remove ${tag.label}`}
              className="p-0.5 hover:text-white sm:p-0"
            >
              <X className="h-3.5 w-3.5 sm:h-2.5 sm:w-2.5" />
            </button>
          </span>

          {parentTag && (
            <button
              type="button"
              onClick={() => removeDraftTagParent(parentTag.slug, tag.slug)}
              aria-label={`Unlink ${parentTag.label} from ${tag.label}`}
              title={`Move out from ${parentTag.label}`}
              className="inline-flex items-center gap-1 rounded border border-purple-400/40 bg-purple-950/60 px-2 py-1 text-xs text-purple-200 hover:border-[#FF2E54] hover:text-white sm:gap-0.5 sm:px-1.5 sm:py-0.5 sm:text-[10px]"
            >
              <Unlink className="h-3 w-3 sm:h-2.5 sm:w-2.5" aria-hidden="true" />
              <span>{parentTag.label}</span>
            </button>
          )}

          {tagDrafts.length > 1 && eligibleParents.length > 0 && (
            <select
              aria-label={`${t('library.addParentTag')} ${tag.label}`}
              value=""
              onChange={(e) => {
                if (e.target.value) {
                  addDraftTagParent(e.target.value, tag.slug);
                }
              }}
              className="w-full rounded border border-pink-500/35 bg-[#1F0722] px-2 py-1.5 text-xs text-pink-200 focus:border-[#FF2A85] focus:outline-none sm:ml-auto sm:w-auto sm:px-1.5 sm:py-0.5 sm:text-[10px]"
            >
              <option value="">{t('library.addParentTag')}</option>
              {eligibleParents.map((parent) => (
                <option key={parent.slug} value={parent.slug}>
                  {parent.label}
                </option>
              ))}
            </select>
          )}
        </div>

        <div className="ml-4 space-y-1 border-l border-[#FF1E8A]/35 pl-2.5">
          {childTags.length > 0 ? (
            childTags.map((child) => renderTreeNode(child, tag, nextAncestors))
          ) : (
            <div className="flex items-center gap-1 py-0.5 text-[10px] italic text-pink-300/65">
              <CornerDownRight className="h-2.5 w-2.5 shrink-0" aria-hidden="true" />
              <span>{t('library.tagThisList')}</span>
            </div>
          )}
        </div>
      </div>
    );
  };

  const availableSuggestions = tagSuggestions.filter(
    (s) => !tagDrafts.some((d) => d.slug === s.slug),
  );
  const visibleSuggestions = availableSuggestions.slice(0, visibleCount);
  const hasMoreSuggestions = visibleCount < availableSuggestions.length;

  useEffect(() => {
    if (!hasMoreSuggestions || typeof IntersectionObserver === 'undefined') {
      return;
    }
    const root = pickerScrollRef.current;
    const sentinel = pickerSentinelRef.current;
    if (!root || !sentinel) {
      return;
    }
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) {
          setVisibleCount((prev) => Math.min(availableSuggestions.length, prev + TAG_PAGE_SIZE));
        }
      },
      { root, rootMargin: '24px' },
    );
    observer.observe(sentinel);
    return () => observer.disconnect();
  }, [availableSuggestions.length, hasMoreSuggestions, visibleCount]);

  return (
    <div className="space-y-3 rounded border border-[#FF1E8A]/45 bg-[#090118] p-3 sm:space-y-2.5 sm:p-2.5">
      {tagDrafts.length > 0 && (
        <div className="space-y-1.5">
          <p className="text-[11px] font-bold uppercase tracking-wider text-pink-300/75 sm:text-[10px]">
            {t('library.tagTreePreviewHint')}
          </p>
          <div className="scrollbar-none max-h-60 space-y-1.5 overflow-y-auto overscroll-contain pr-1 sm:max-h-48">
            {rootTags.map((root) => renderTreeNode(root, null, new Set()))}
          </div>
        </div>
      )}

      <input
        type="text"
        value={tagSearchQuery}
        onChange={(e) => {
          setTagSearchQuery(e.target.value);
          setVisibleCount(TAG_PAGE_SIZE);
        }}
        placeholder={t('library.tagSearchPlaceholder')}
        className="w-full rounded border border-pink-500/45 bg-[#1F0722] px-2.5 py-2 text-sm text-white placeholder-pink-300/40 focus:border-[#FF2A85] focus:outline-none sm:px-2 sm:py-1 sm:text-xs"
      />

      {visibleSuggestions.length > 0 && (
        <div className="space-y-1.5 sm:space-y-1">
          {!debouncedTagQuery.trim() && (
            <p className="text-[11px] font-bold uppercase tracking-wider text-pink-300/75 sm:text-[10px]">
              {t('library.curatedTagsHint')}
            </p>
          )}
          <div
            ref={pickerScrollRef}
            className="scrollbar-none max-h-44 overflow-y-auto overscroll-contain pr-1 sm:max-h-32"
            onScroll={(e) => {
              const el = e.currentTarget;
              if (
                hasMoreSuggestions &&
                el.scrollTop + el.clientHeight >= el.scrollHeight - 24
              ) {
                setVisibleCount((prev) => Math.min(availableSuggestions.length, prev + TAG_PAGE_SIZE));
              }
            }}
          >
            <div className="flex flex-wrap gap-1.5 sm:gap-1">
              {visibleSuggestions.map((suggestion) => (
                <button
                  key={suggestion.slug}
                  type="button"
                  disabled={tagDrafts.length >= 10}
                  onClick={() => addDraftTag(suggestion)}
                  className="rounded border border-pink-500/40 bg-[#1F0722] px-2.5 py-1.5 text-xs lowercase text-pink-200 hover:border-[#FF2A85] hover:text-white disabled:opacity-40 sm:px-1.5 sm:py-0.5 sm:text-[10px]"
                >
                  + {suggestion.label}
                </button>
              ))}
            </div>
            {hasMoreSuggestions && <div ref={pickerSentinelRef} className="h-1 w-full" aria-hidden="true" />}
          </div>
        </div>
      )}

      <div className="flex flex-col gap-2 text-xs text-pink-200/75 sm:flex-row sm:items-center sm:justify-between sm:text-[10px]">
        <span>{t('library.tagLimitHint')}</span>
        <div className="flex gap-2 sm:gap-1.5">
          <button
            type="button"
            onClick={onCancel}
            disabled={saving}
            className="flex-1 rounded border border-pink-500/40 px-3 py-1.5 text-xs text-pink-200 hover:text-white disabled:opacity-50 sm:flex-initial sm:px-2 sm:py-0.5 sm:text-[10px]"
          >
            {t('common.cancel')}
          </button>
          <button
            type="button"
            disabled={saving}
            onClick={() => void onSave(tagDrafts, tagLinkDrafts)}
            className="flex-1 rounded bg-[#FF2A85] px-3 py-1.5 text-xs font-bold text-white disabled:opacity-50 sm:flex-initial sm:px-2 sm:py-0.5 sm:text-[10px]"
          >
            {saveLabel ?? t('library.saveTags')}
          </button>
        </div>
      </div>
    </div>
  );
}
