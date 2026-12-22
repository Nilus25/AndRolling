import { CA_GENRES, CA_MEDIA_TYPES } from '../../i18n/ca';
import type { Locale } from '../../i18n/types';
import type { FilterMetadata } from '../../types/api';
import { parseQueryChips } from './chips';
import { normalizeKey, unquote } from './lexer';
import {
  BOOLEAN_FLAG_BY_KIND,
  formatNumericComparisonValue,
  formatTextFieldRaw,
  isBooleanFlagChip,
  isNegatedBooleanFlag,
  stripTermPrefix,
} from './registry';
import { assertNever, type BooleanFlagChip, type QueryChip } from './types';

const CANONICAL_CA_GENRES: Record<string, string> = Object.fromEntries(
  Object.entries(CA_GENRES).map(([key, value]) => [normalizeKey(key), value]),
);

const CANONICAL_EN_GENRES: Record<string, string> = Object.fromEntries(
  Object.keys(CA_GENRES).map((key) => [normalizeKey(key), key]),
);

const EN_MEDIA_TYPE_PLURALS: Record<string, string> = {
  movie: 'movies',
  tvseries: 'TV series',
  tvminiseries: 'TV miniseries',
  tvmovie: 'TV movies',
  tvspecial: 'TV specials',
  tvshort: 'TV shorts',
  short: 'short films',
  video: 'videos',
  videogame: 'video games',
};

const CA_MEDIA_TYPE_PLURALS: Record<string, string> = {
  movie: 'pel·lícules',
  tvseries: 'sèries de TV',
  tvminiseries: 'minisèries de TV',
  tvmovie: 'pel·lícules de TV',
  tvspecial: 'especials de TV',
  tvshort: 'curts de TV',
  short: 'curtmetratges',
  video: 'vídeos',
  videogame: 'videojocs',
};

function capitalizeFirst(text: string): string {
  if (!text) return text;
  const first = text[0];
  if (first === first.toUpperCase()) return text;
  return `${first.toUpperCase()}${text.slice(1)}`;
}

function formatGenreLabel(raw: string, locale: Locale): string {
  const cleaned = stripTermPrefix(raw);
  const key = normalizeKey(cleaned);
  if (locale === 'ca') {
    const caLabel = CANONICAL_CA_GENRES[key];
    return caLabel ? caLabel.toLowerCase() : cleaned.toLowerCase();
  }
  return CANONICAL_EN_GENRES[key] ?? cleaned;
}

function formatMediaTypeLabel(raw: string, locale: Locale): string {
  const cleaned = stripTermPrefix(raw);
  const key = normalizeKey(cleaned);
  if (locale === 'ca') {
    return (
      CA_MEDIA_TYPE_PLURALS[key] ??
      CA_MEDIA_TYPES[cleaned]?.toLowerCase() ??
      cleaned.toLowerCase()
    );
  }
  return EN_MEDIA_TYPE_PLURALS[key] ?? cleaned;
}

function formatFlagLeaf(chip: BooleanFlagChip, locale: Locale, negatedOverride?: boolean): string {
  const baseNegated = isNegatedBooleanFlag(chip.raw);
  const negated = negatedOverride ? !baseNegated : baseNegated;
  return BOOLEAN_FLAG_BY_KIND[chip.kind].formatLabel(negated, locale);
}

type PreviewNode =
  | { type: 'and'; children: PreviewNode[] }
  | { type: 'or'; children: PreviewNode[] }
  | { type: 'not'; child: PreviewNode }
  | { type: 'leaf'; chip: QueryChip };

function parsePreviewAst(chips: QueryChip[]): PreviewNode | null {
  if (chips.length === 0) return null;
  let idx = 0;

  function parseOr(): PreviewNode | null {
    const first = parseAnd();
    if (!first) return null;
    const items: PreviewNode[] = [first];
    while (idx < chips.length && chips[idx].kind === 'operator' && chips[idx].raw === 'OR') {
      idx++;
      const next = parseAnd();
      if (!next) break;
      items.push(next);
    }
    return items.length === 1 ? items[0] : { type: 'or', children: items };
  }

  function parseAnd(): PreviewNode | null {
    const first = parseNot();
    if (!first) return null;
    const items: PreviewNode[] = [first];
    while (idx < chips.length && chips[idx].kind === 'operator' && chips[idx].raw === 'AND') {
      idx++;
      const next = parseNot();
      if (!next) break;
      items.push(next);
    }
    return items.length === 1 ? items[0] : { type: 'and', children: items };
  }

  function parseNot(): PreviewNode | null {
    if (idx < chips.length && chips[idx].kind === 'not') {
      idx++;
      const operand = parseNot();
      if (!operand) return null;
      return { type: 'not', child: operand };
    }
    return parsePrimary();
  }

  function parsePrimary(): PreviewNode | null {
    if (idx >= chips.length) return null;
    const chip = chips[idx];
    if (chip.kind === 'paren' && chip.raw === '(') {
      idx++;
      const inner = parseOr();
      if (idx < chips.length && chips[idx].kind === 'paren' && chips[idx].raw === ')') {
        idx++;
      }
      return inner;
    }
    if (chip.kind === 'paren' && chip.raw === ')') {
      return null;
    }
    idx++;
    return { type: 'leaf', chip };
  }

  return parseOr();
}

function renderLeaf(chip: QueryChip, locale: Locale): string {
  switch (chip.kind) {
    case 'genre':
      return formatGenreLabel(chip.raw, locale);
    case 'mediaType':
      return formatMediaTypeLabel(chip.raw, locale);
    case 'comparison':
      return formatNumericComparisonValue(chip.raw, locale);
    case 'text':
      return formatTextFieldRaw(chip.raw, locale);
    case 'seen':
    case 'started':
    case 'rated':
    case 'sequel':
    case 'subscriptions':
      return formatFlagLeaf(chip, locale);
    case 'operator':
    case 'not':
    case 'paren':
    case 'unknown':
      return unquote(chip.raw);
    default:
      return assertNever(chip);
  }
}

function joinNaturalList(items: string[], conjunction: string, useOxfordComma: boolean): string {
  if (items.length === 0) return '';
  if (items.length === 1) return items[0];
  if (items.length === 2) return `${items[0]} ${conjunction} ${items[1]}`;
  const head = items.slice(0, -1).join(', ');
  const tail = items[items.length - 1];
  return useOxfordComma ? `${head}, ${conjunction} ${tail}` : `${head} ${conjunction} ${tail}`;
}

function renderNode(node: PreviewNode, locale: Locale, parentType?: 'and' | 'or'): string {
  if (node.type === 'leaf') {
    return renderLeaf(node.chip, locale);
  }

  if (node.type === 'not') {
    if (node.child.type === 'leaf' && isBooleanFlagChip(node.child.chip)) {
      return formatFlagLeaf(node.child.chip, locale, true);
    }
    if (
      node.child.type === 'leaf' &&
      node.child.chip.kind === 'text' &&
      node.child.chip.field &&
      ['list', 'watchlist', 'in_list'].includes(node.child.chip.field.toLowerCase())
    ) {
      return locale === 'ca'
        ? `fora de la llista "${node.child.chip.value}"`
        : `not in list "${node.child.chip.value}"`;
    }
    if (node.child.type === 'not') {
      return renderNode(node.child.child, locale, parentType);
    }
    const inner = renderNode(node.child, locale);
    const wrapped = node.child.type === 'and' || node.child.type === 'or' ? `(${inner})` : inner;
    return locale === 'ca' ? `sense ${wrapped}` : `not ${wrapped}`;
  }

  if (node.type === 'or') {
    const parts = node.children.map((child) => renderNode(child, locale, 'or'));
    const joined = joinNaturalList(parts, locale === 'ca' ? 'o' : 'or', false);
    return parentType === 'and' ? `(${joined})` : joined;
  }

  const parts = node.children.map((child) => renderNode(child, locale, 'and'));
  const joined = joinNaturalList(parts, locale === 'ca' ? 'i' : 'and', false);
  return parentType === 'or' ? `(${joined})` : joined;
}

export function chipsToPlainEnglishPreview(chips: QueryChip[], locale: Locale = 'en'): string {
  if (chips.length === 0) return '';

  const ast = parsePreviewAst(chips);
  if (!ast) {
    return capitalizeFirst(chips.map((c) => renderLeaf(c, locale)).join(' '));
  }

  const rendered = renderNode(ast, locale);
  return capitalizeFirst(rendered);
}

export function toPlainEnglishPreview(
  query: string,
  metadata: FilterMetadata | null,
  locale: Locale = 'en',
): string {
  const trimmed = query.trim();
  if (!trimmed) return '';
  return chipsToPlainEnglishPreview(parseQueryChips(trimmed, metadata), locale);
}
