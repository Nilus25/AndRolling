import type { WatchlistResponse, WatchlistTagResponse } from '../types/api';

export interface TagTreeNode {
  key: string;
  label: string;
  slug: string | null;
  lists: WatchlistResponse[];
  children: TagTreeNode[];
}

interface MutableTagTreeNode {
  key: string;
  label: string;
  slug: string | null;
  lists: WatchlistResponse[];
  childrenMap: Map<string, MutableTagTreeNode>;
}

function isGeneralNode(node: { slug: string | null }): boolean {
  return node.slug === null || node.slug === 'general';
}

function finalizeTagNodes(map: Map<string, MutableTagTreeNode>): TagTreeNode[] {
  return Array.from(map.values())
    .sort((a, b) => {
      if (isGeneralNode(a) && !isGeneralNode(b)) return -1;
      if (!isGeneralNode(a) && isGeneralNode(b)) return 1;
      return a.label.localeCompare(b.label);
    })
    .map((node) => ({
      key: node.key,
      label: node.label,
      slug: node.slug,
      lists: node.lists,
      children: finalizeTagNodes(node.childrenMap),
    }));
}

export function buildTagTree(lists: WatchlistResponse[], generalLabel: string): TagTreeNode[] {
  const rootMap = new Map<string, MutableTagTreeNode>();
  const generalLists: WatchlistResponse[] = [];

  for (const list of lists) {
    const tags = list.tags ?? [];
    if (tags.length === 0) {
      generalLists.push(list);
      continue;
    }

    const tagBySlug = new Map<string, WatchlistTagResponse>();
    for (const tag of tags) {
      tagBySlug.set(tag.slug, tag);
    }

    const childrenByParent = new Map<string, string[]>();
    const incomingCount = new Map<string, number>();
    for (const link of list.tagLinks ?? []) {
      if (
        link.parentSlug === link.childSlug ||
        !tagBySlug.has(link.parentSlug) ||
        !tagBySlug.has(link.childSlug)
      ) {
        continue;
      }
      const existing = childrenByParent.get(link.parentSlug) ?? [];
      if (!existing.includes(link.childSlug)) {
        existing.push(link.childSlug);
        childrenByParent.set(link.parentSlug, existing);
        incomingCount.set(link.childSlug, (incomingCount.get(link.childSlug) ?? 0) + 1);
      }
    }

    const roots = tags.filter((tag) => (incomingCount.get(tag.slug) ?? 0) === 0);
    const effectiveRoots = roots.length > 0 ? roots : tags;

    const placeAt = (
      slug: string,
      targetMap: Map<string, MutableTagTreeNode>,
      pathPrefix: string,
      visited: Set<string>,
    ) => {
      const tag = tagBySlug.get(slug);
      if (!tag) return;
      const nodeKey = pathPrefix ? `${pathPrefix}/${slug}` : slug;
      let node = targetMap.get(slug);
      if (!node) {
        node = {
          key: nodeKey,
          label: tag.label,
          slug: tag.slug,
          lists: [],
          childrenMap: new Map<string, MutableTagTreeNode>(),
        };
        targetMap.set(slug, node);
      }
      const nextVisited = new Set(visited);
      nextVisited.add(slug);
      const nextChildren = (childrenByParent.get(slug) ?? []).filter(
        (childSlug) => !nextVisited.has(childSlug),
      );
      if (nextChildren.length === 0) {
        if (!node.lists.some((existing) => existing.id === list.id)) {
          node.lists.push(list);
        }
        return;
      }
      for (const childSlug of nextChildren) {
        placeAt(childSlug, node.childrenMap, nodeKey, nextVisited);
      }
    };

    for (const root of effectiveRoots) {
      placeAt(root.slug, rootMap, '', new Set<string>());
    }
  }

  if (generalLists.length > 0) {
    const existingGeneral = rootMap.get('general');
    if (existingGeneral) {
      for (const list of generalLists) {
        if (!existingGeneral.lists.some((item) => item.id === list.id)) {
          existingGeneral.lists.push(list);
        }
      }
    } else {
      rootMap.set('general', {
        key: '__general__',
        label: generalLabel,
        slug: null,
        lists: generalLists,
        childrenMap: new Map<string, MutableTagTreeNode>(),
      });
    }
  }

  return finalizeTagNodes(rootMap);
}

function collectNodeListIds(node: TagTreeNode, acc: Set<string>): void {
  for (const list of node.lists) {
    acc.add(list.id);
  }
  for (const child of node.children) {
    collectNodeListIds(child, acc);
  }
}

export function countNodeLists(node: TagTreeNode): number {
  const ids = new Set<string>();
  collectNodeListIds(node, ids);
  return ids.size;
}

export function findTagNodeKeysForList(
  nodes: TagTreeNode[],
  listId: string,
  nodePrefix: string,
): string[] {
  const matchedKeys: string[] = [];

  const visit = (node: TagTreeNode): boolean => {
    let found = node.lists.some((list) => list.id === listId);
    for (const child of node.children) {
      if (visit(child)) {
        found = true;
      }
    }
    if (found) {
      matchedKeys.push(`${nodePrefix}:${node.key}`);
    }
    return found;
  };

  for (const node of nodes) {
    visit(node);
  }

  return matchedKeys;
}
