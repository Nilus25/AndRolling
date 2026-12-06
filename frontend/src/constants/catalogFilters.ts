export const IGNORED_STUDIO_NAMES: ReadonlySet<string> = new Set([
  'about:blank',
]);

export function isIgnoredStudioName(name: string | null | undefined): boolean {
  if (!name) return true;
  const normalized = name.trim().toLowerCase();
  return normalized.length === 0 || IGNORED_STUDIO_NAMES.has(normalized);
}
