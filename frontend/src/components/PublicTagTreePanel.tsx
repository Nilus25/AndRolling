import { memo, useMemo, useState } from 'react';
import { ChevronDown, ChevronRight, Sparkles, Tag, X } from 'lucide-react';
import { useI18n } from '../i18n';
import type { PublicTagTreeNodeResponse } from '../types/api';

interface PublicTagTreePanelProps {
  nodes: PublicTagTreeNodeResponse[];
  loading: boolean;
  activeTagSlug: string | null;
  onSelectTag: (slug: string | null) => void;
}

function findTagPath(
  nodes: PublicTagTreeNodeResponse[],
  targetSlug: string,
  trail: PublicTagTreeNodeResponse[] = [],
): PublicTagTreeNodeResponse[] | null {
  for (const node of nodes) {
    const nextTrail = [...trail, node];
    if (node.slug === targetSlug) {
      return nextTrail;
    }
    if (node.children.length > 0) {
      const found = findTagPath(node.children, targetSlug, nextTrail);
      if (found) return found;
    }
  }
  return null;
}

export const PublicTagTreePanel = memo(function PublicTagTreePanel({
  nodes,
  loading,
  activeTagSlug,
  onSelectTag,
}: PublicTagTreePanelProps) {
  const { t, formatNumber } = useI18n();
  const [open, setOpen] = useState(false);
  const [expandedSlugs, setExpandedSlugs] = useState<Record<string, boolean>>({});

  const activePath = useMemo(() => {
    if (!activeTagSlug) return null;
    return findTagPath(nodes, activeTagSlug);
  }, [activeTagSlug, nodes]);

  const toggleExpand = (slug: string) => {
    setExpandedSlugs((prev) => ({ ...prev, [slug]: !prev[slug] }));
  };

  const renderNode = (node: PublicTagTreeNodeResponse, depth: number) => {
    const hasChildren = node.children.length > 0;
    const isExpanded = Boolean(expandedSlugs[node.slug]);
    const isActive = activeTagSlug === node.slug;

    return (
      <div key={node.slug} role="treeitem" aria-expanded={hasChildren ? isExpanded : undefined}>
        <div
          className="flex items-center gap-1 py-0.5"
          style={{ paddingLeft: `${depth * 14}px` }}
        >
          {hasChildren ? (
            <button
              type="button"
              onClick={() => toggleExpand(node.slug)}
              aria-label={`${isExpanded ? 'Collapse' : 'Expand'} ${node.label}`}
              className="inline-flex h-5 w-5 shrink-0 items-center justify-center rounded text-pink-300/80 hover:bg-[#FF1E8A]/15 hover:text-white"
            >
              {isExpanded ? (
                <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
              )}
            </button>
          ) : (
            <span className="inline-block h-5 w-5 shrink-0" aria-hidden="true" />
          )}
          <button
            type="button"
            onClick={() => onSelectTag(isActive ? null : node.slug)}
            aria-pressed={isActive}
            className={`inline-flex min-w-0 items-center gap-1.5 rounded border px-2 py-0.5 text-[11px] transition ${
              isActive
                ? 'border-[#FF2A85] bg-[#FF2A85] font-bold text-white'
                : node.curated
                  ? 'border-[#FF5CA8]/45 bg-[#1F0722] text-pink-100 hover:border-[#FF5CA8]'
                  : 'border-[#FF1E8A]/25 bg-[#090118]/80 text-pink-200/85 hover:border-[#FF5CA8]/60 hover:text-white'
            }`}
          >
            {node.curated && (
              <Sparkles
                className={`h-2.5 w-2.5 shrink-0 ${isActive ? 'text-white' : 'text-[#FFE600]'}`}
                aria-hidden="true"
              />
            )}
            <span className="truncate lowercase">{node.label}</span>
            <span
              className={`font-mono text-[10px] ${
                isActive ? 'text-pink-100' : 'text-pink-300/70'
              }`}
            >
              ({formatNumber(node.watchlistCount)})
            </span>
          </button>
        </div>
        {hasChildren && isExpanded && (
          <div role="group" className="border-l border-[#FF1E8A]/20 ml-2.5 pl-1">
            {node.children.map((child) => renderNode(child, depth + 1))}
          </div>
        )}
      </div>
    );
  };

  if (!loading && nodes.length === 0 && !activeTagSlug) {
    return null;
  }

  return (
    <div className="space-y-1.5">
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => setOpen((prev) => !prev)}
          aria-expanded={open}
          className={`inline-flex w-fit items-center gap-1.5 rounded border px-2.5 py-1 text-[11px] font-bold transition ${
            open
              ? 'border-[#FF5CA8] bg-[#FF1E8A]/20 text-white'
              : 'border-[#FF1E8A]/40 bg-[#090118]/80 text-pink-200 hover:border-[#FF5CA8] hover:text-white'
          }`}
        >
          <Tag className="h-3 w-3 text-[#FF5CA8]" aria-hidden="true" />
          <span>{t('library.browseByTagHeading')}</span>
          {nodes.length > 0 && (
            <span className="font-mono text-[10px] text-pink-300/75">
              ({formatNumber(nodes.length)})
            </span>
          )}
          {open ? (
            <ChevronDown className="h-3 w-3" aria-hidden="true" />
          ) : (
            <ChevronRight className="h-3 w-3" aria-hidden="true" />
          )}
        </button>

        {activeTagSlug && (
          <div className="inline-flex flex-wrap items-center gap-1 rounded border border-[#FF2A85] bg-[#FF1E8A]/20 px-2 py-0.5 text-[11px] font-semibold text-[#FF8DC7]">
            {activePath ? (
              activePath.map((node, index) => (
                <span key={node.slug} className="inline-flex items-center gap-1">
                  {index > 0 && <ChevronRight className="h-2.5 w-2.5 text-pink-300/60" aria-hidden="true" />}
                  <button
                    type="button"
                    onClick={() => onSelectTag(node.slug)}
                    className="lowercase hover:text-white"
                  >
                    #{node.label}
                  </button>
                </span>
              ))
            ) : (
              <span className="lowercase">#{activeTagSlug}</span>
            )}
            <button
              type="button"
              onClick={() => onSelectTag(null)}
              aria-label={t('library.clearTagFilter')}
              title={t('library.clearTagFilter')}
              className="ml-0.5 rounded p-0.5 text-pink-200 hover:bg-[#FF2A85]/40 hover:text-white"
            >
              <X className="h-3 w-3" aria-hidden="true" />
            </button>
          </div>
        )}
      </div>

      {open && (
        <div
          role="tree"
          aria-label={t('library.browseByTagHeading')}
          className="max-h-44 overflow-y-auto scrollbar-none rounded border border-[#FF1E8A]/30 bg-[#090118]/90 p-2"
        >
          {loading && nodes.length === 0 ? (
            <div className="space-y-1.5" aria-hidden="true">
              <div className="h-5 w-40 rounded bg-[#FF1E8A]/10" />
              <div className="h-5 w-32 rounded bg-[#FF1E8A]/10" />
            </div>
          ) : nodes.length === 0 ? (
            <p className="text-[11px] text-pink-200/70">{t('library.browseByTagEmpty')}</p>
          ) : (
            <div className="space-y-0.5">{nodes.map((node) => renderNode(node, 0))}</div>
          )}
        </div>
      )}
    </div>
  );
});
