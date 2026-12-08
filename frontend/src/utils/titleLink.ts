import type { MouseEvent } from 'react';

export interface TitleLinkTarget {
  mediaId?: string | null;
  tmdbId?: number | null;
  mediaType?: string | null;
}

export function buildTitleDetailsUrl(
  target: TitleLinkTarget,
  isGuest = false,
): string | null {
  if (typeof window === 'undefined') {
    return null;
  }
  const params = new URLSearchParams();
  if (target.mediaId) {
    params.set('title', target.mediaId);
  } else if (!isGuest && target.tmdbId && target.mediaType) {
    params.set('tmdbId', String(target.tmdbId));
    params.set('tmdbType', target.mediaType);
  } else {
    return null;
  }
  if (isGuest) {
    params.set('guest', '1');
  }
  const basePath = window.location.pathname || '/';
  return `${basePath}?${params.toString()}`;
}

export function openTitleDetailsInNewTab(
  target: TitleLinkTarget,
  isGuest = false,
): void {
  const url = buildTitleDetailsUrl(target, isGuest);
  if (!url || typeof window === 'undefined') {
    return;
  }
  window.open(url, '_blank', 'noopener,noreferrer');
}

export function preventMiddleClickScroll(event: MouseEvent): void {
  if (event.button === 1) {
    event.preventDefault();
  }
}

export function handleMiddleClickNewTab(
  event: MouseEvent,
  target: TitleLinkTarget,
  isGuest = false,
): void {
  if (event.button !== 1) {
    return;
  }
  event.preventDefault();
  event.stopPropagation();
  openTitleDetailsInNewTab(target, isGuest);
}
