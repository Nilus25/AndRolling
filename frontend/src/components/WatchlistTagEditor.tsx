import { useEffect, useState } from 'react';
import { X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useI18n } from '../i18n';
import type { WatchlistTagLinkResponse, WatchlistTagResponse } from '../types/api';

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
  const debouncedTagQuery = useDebouncedValue(tagSearchQuery, 200);

  useEffect(() => {
    const controller = new AbortController();
    const limit = debouncedTagQuery.trim() ? 10 : 30;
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

  return (
    <div className="space-y-2 rounded border border-[#FF1E8A]/45 bg-[#090118] p-2">
      {tagDrafts.length > 0 && (
        <div className="space-y-1.5">
          {tagDrafts.map((tag) => {
            const currentParents = tagLinkDrafts.filter((l) => l.childSlug === tag.slug);
            const eligibleParents = tagDrafts.filter(
              (candidate) =>
                candidate.slug !== tag.slug &&
                !currentParents.some((p) => p.parentSlug === candidate.slug) &&
                !wouldCreateTagCycle(candidate.slug, tag.slug, tagLinkDrafts),
            );
            return (
              <div
                key={tag.slug}
                className="flex flex-wrap items-center gap-1.5 rounded border border-[#FF1E8A]/25 bg-[#14062B]/70 px-1.5 py-1"
              >
                <span className="inline-flex items-center gap-1 rounded bg-[#FF1E8A]/20 px-1.5 py-0.5 text-[10px] font-semibold text-[#FF8DC7]">
                  {tag.label}
                  <button
                    type="button"
                    onClick={() => removeDraftTag(tag.slug)}
                    aria-label={`Remove ${tag.label}`}
                    className="hover:text-white"
                  >
                    <X className="h-2.5 w-2.5" />
                  </button>
                </span>
                {tagDrafts.length > 1 && (
                  <>
                    {currentParents.length > 0 && (
                      <span className="text-[10px] text-pink-200/70">
                        {t('library.tagParentsLabel')}:
                      </span>
                    )}
                    {currentParents.map((link) => {
                      const parentLabel =
                        tagDrafts.find((d) => d.slug === link.parentSlug)?.label ?? link.parentSlug;
                      return (
                        <span
                          key={`${link.parentSlug}->${link.childSlug}`}
                          className="inline-flex items-center gap-0.5 rounded border border-purple-400/40 bg-purple-950/60 px-1.5 py-0.5 text-[10px] text-purple-200"
                        >
                          {parentLabel}
                          <button
                            type="button"
                            onClick={() => removeDraftTagParent(link.parentSlug, tag.slug)}
                            aria-label={`Unlink ${parentLabel} from ${tag.label}`}
                            className="hover:text-white"
                          >
                            <X className="h-2.5 w-2.5" />
                          </button>
                        </span>
                      );
                    })}
                    {eligibleParents.length > 0 && (
                      <select
                        aria-label={`${t('library.addParentTag')} ${tag.label}`}
                        value=""
                        onChange={(e) => {
                          if (e.target.value) {
                            addDraftTagParent(e.target.value, tag.slug);
                          }
                        }}
                        className="rounded border border-pink-500/35 bg-[#1F0722] px-1.5 py-0.5 text-[10px] text-pink-200 focus:border-[#FF2A85] focus:outline-none"
                      >
                        <option value="">{t('library.addParentTag')}</option>
                        {eligibleParents.map((parent) => (
                          <option key={parent.slug} value={parent.slug}>
                            {parent.label}
                          </option>
                        ))}
                      </select>
                    )}
                  </>
                )}
              </div>
            );
          })}
        </div>
      )}
      <input
        type="text"
        value={tagSearchQuery}
        onChange={(e) => setTagSearchQuery(e.target.value)}
        placeholder={t('library.tagSearchPlaceholder')}
        className="w-full rounded border border-pink-500/45 bg-[#1F0722] px-2 py-1 text-xs text-white placeholder-pink-300/40 focus:border-[#FF2A85] focus:outline-none"
      />
      {tagSuggestions.length > 0 && (
        <div className="space-y-1">
          {!debouncedTagQuery.trim() && (
            <p className="text-[10px] font-bold uppercase tracking-wider text-pink-300/75">
              {t('library.curatedTagsHint')}
            </p>
          )}
          <div className="flex max-h-24 flex-wrap gap-1 overflow-y-auto">
            {tagSuggestions
              .filter((s) => !tagDrafts.some((d) => d.slug === s.slug))
              .map((suggestion) => (
                <button
                  key={suggestion.slug}
                  type="button"
                  disabled={tagDrafts.length >= 10}
                  onClick={() => addDraftTag(suggestion)}
                  className="rounded border border-pink-500/40 bg-[#1F0722] px-1.5 py-0.5 text-[10px] text-pink-200 hover:border-[#FF2A85] hover:text-white disabled:opacity-40"
                >
                  + {suggestion.label}
                </button>
              ))}
          </div>
        </div>
      )}
      <div className="flex items-center justify-between text-[10px] text-pink-200/75">
        <span>{t('library.tagLimitHint')}</span>
        <div className="flex gap-1.5">
          <button
            type="button"
            onClick={onCancel}
            disabled={saving}
            className="rounded border border-pink-500/40 px-2 py-0.5 text-pink-200 hover:text-white disabled:opacity-50"
          >
            {t('common.cancel')}
          </button>
          <button
            type="button"
            disabled={saving}
            onClick={() => void onSave(tagDrafts, tagLinkDrafts)}
            className="rounded bg-[#FF2A85] px-2 py-0.5 font-bold text-white disabled:opacity-50"
          >
            {saveLabel ?? t('library.saveTags')}
          </button>
        </div>
      </div>
    </div>
  );
}
