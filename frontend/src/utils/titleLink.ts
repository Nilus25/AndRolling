import type { MouseEvent } from 'react';
import { buildTitlePath, stripLocalePrefix, type AppLanguage } from './slug';

export interface TitleLinkTarget {
  mediaId?: string | null;
  title?: string | null;
  releaseYear?: number | null;
  tmdbId?: number | null;
  mediaType?: string | null;
  lang?: AppLanguage;
}

export function buildTitleDetailsUrl(
  target: TitleLinkTarget,
  isGuest = false,
): string | null {
  if (typeof window === 'undefined') {
    return null;
  }
  const detectedLang =
    target.lang ?? stripLocalePrefix(window.location.pathname || '/').lang;
  if (target.mediaId) {
    return buildTitlePath({
      mediaId: target.mediaId,
      title: target.title,
      releaseYear: target.releaseYear,
      lang: detectedLang,
    });
  }
  if (!isGuest && target.tmdbId && target.mediaType) {
    const params = new URLSearchParams();
    params.set('tmdbId', String(target.tmdbId));
    params.set('tmdbType', target.mediaType);
    const basePath = detectedLang === 'ca' ? '/ca/' : '/';
    return `${basePath}?${params.toString()}`;
  }
  return null;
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
