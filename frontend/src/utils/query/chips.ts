import type { FilterMetadata, QueryFlavor } from '../../types/api';
import { formatOperatorLabel } from './flavors';
import { buildLookupSets, formatTerm, normalizeKey, tokenizeRawDetailed, unquote } from './lexer';
import {
  MEDIA_TYPE_FIELD_NAMES,
  NUMERIC_FIELDS,
  PREFIX_FIELD_REGEX,
  TEXT_FIELDS,
  normalizeFieldKey,
  type ChipKind,
  type QueryChip,
  type RawToken,
} from './types';

let chipCounter = 0;

function nextChipId(prefix: string): string {
  chipCounter += 1;
  return `${prefix}-${chipCounter}`;
}

function isAssignmentToken(token: RawToken | undefined): boolean {
  return Boolean(token && (token.type === 'COLON' || token.text === '=' || token.text === '=='));
}

function isTextValueToken(token: RawToken | undefined): boolean {
  return Boolean(token && (token.type === 'STRING' || token.type === 'WORD' || token.type === 'NUMBER'));
}

function consumePhraseFrom(
  tokens: RawToken[],
  startIndex: number,
  lookupKeys: Set<string>,
): { rawValue: string; nextIndex: number; endOffset: number } | null {
  const first = tokens[startIndex];
  if (!first) return null;
  if (first.type === 'STRING') {
    return { rawValue: first.raw, nextIndex: startIndex + 1, endOffset: first.end };
  }
  if (first.type !== 'WORD') {
    return null;
  }
  let matchedLen = 1;
  const maxWords = 4;
  for (let len = 2; len <= maxWords && startIndex + len - 1 < tokens.length; len++) {
    const slice = tokens.slice(startIndex, startIndex + len);
    if (slice.some((t) => t.type !== 'WORD')) break;
    const candidateKey = normalizeKey(slice.map((t) => t.text).join(' '));
    if (lookupKeys.has(candidateKey)) {
      matchedLen = len;
    }
  }
  const lastTok = tokens[startIndex + matchedLen - 1];
  const phrase = tokens
    .slice(startIndex, startIndex + matchedLen)
    .map((t) => t.text)
    .join(' ');
  return {
    rawValue: formatTerm(phrase),
    nextIndex: startIndex + matchedLen,
    endOffset: lastTok.end,
  };
}

export function parseQueryChips(query: string, metadata: FilterMetadata | null): QueryChip[] {
  if (!query.trim()) return [];
  const { tokens, error } = tokenizeRawDetailed(query);
  if (error) {
    return [
      {
        id: 'raw-0',
        kind: 'unknown',
        raw: query.trim(),
        span: { start: 0, end: query.length },
      },
    ];
  }

  const { genreKeys, typeKeys } = buildLookupSets(metadata);
  const chips: QueryChip[] = [];
  let i = 0;

  while (i < tokens.length && tokens[i].type !== 'EOF') {
    const tok = tokens[i];
    const next = tokens[i + 1];

    if (tok.type === 'AND' || tok.type === 'OR') {
      chips.push({
        id: `c-${i}`,
        kind: 'operator',
        raw: tok.type,
        span: { start: tok.position, end: tok.end },
      });
      i++;
      continue;
    }
    if (tok.type === 'NOT') {
      chips.push({
        id: `c-${i}`,
        kind: 'not',
        raw: 'NOT',
        span: { start: tok.position, end: tok.end },
      });
      i++;
      continue;
    }
    if (tok.type === 'LPAREN' || tok.type === 'RPAREN') {
      chips.push({
        id: `c-${i}`,
        kind: 'paren',
        raw: tok.raw,
        span: { start: tok.position, end: tok.end },
      });
      i++;
      continue;
    }
    if (tok.type === 'WORD') {
      const fieldKey = normalizeFieldKey(tok.text);
      const valTok = tokens[i + 2];
      if (NUMERIC_FIELDS.has(fieldKey) && next?.type === 'COMP' && valTok?.type === 'NUMBER') {
        chips.push({
          id: `c-${i}`,
          kind: 'comparison',
          raw: `${tok.text} ${next.raw} ${valTok.raw}`,
          span: { start: tok.position, end: valTok.end },
        });
        i += 3;
        continue;
      }
      if (TEXT_FIELDS.has(fieldKey) && isAssignmentToken(next) && isTextValueToken(valTok)) {
        chips.push({
          id: `c-${i}`,
          kind: 'text',
          raw: `${tok.text}:${valTok.raw}`,
          span: { start: tok.position, end: valTok.end },
        });
        i += 3;
        continue;
      }
      if ((fieldKey === 'genre' || MEDIA_TYPE_FIELD_NAMES.has(fieldKey)) && isAssignmentToken(next)) {
        const isGenre = fieldKey === 'genre';
        const consumed = consumePhraseFrom(tokens, i + 2, isGenre ? genreKeys : typeKeys);
        if (consumed) {
          chips.push({
            id: `c-${i}`,
            kind: isGenre ? 'genre' : 'mediaType',
            raw: `${tok.text}:${consumed.rawValue}`,
            span: { start: tok.position, end: consumed.endOffset },
          });
          i = consumed.nextIndex;
          continue;
        }
      }
      if (fieldKey === 'seen') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({
            id: `c-${i}`,
            kind: 'seen',
            raw: `seen ${next.raw} ${flagLower}`,
            span: { start: tok.position, end: flagToken.end },
          });
          i += 3;
        } else {
          chips.push({
            id: `c-${i}`,
            kind: 'seen',
            raw: 'seen',
            span: { start: tok.position, end: tok.end },
          });
          i++;
        }
        continue;
      }
      if (fieldKey === 'unseen') {
        chips.push({
          id: `c-${i}`,
          kind: 'seen',
          raw: 'unseen',
          span: { start: tok.position, end: tok.end },
        });
        i++;
        continue;
      }
      if (fieldKey === 'started') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({
            id: `c-${i}`,
            kind: 'started',
            raw: `started ${next.raw} ${flagLower}`,
            span: { start: tok.position, end: flagToken.end },
          });
          i += 3;
        } else {
          chips.push({
            id: `c-${i}`,
            kind: 'started',
            raw: 'started',
            span: { start: tok.position, end: tok.end },
          });
          i++;
        }
        continue;
      }
      if (fieldKey === 'rated') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({
            id: `c-${i}`,
            kind: 'rated',
            raw: `rated ${next.raw} ${flagLower}`,
            span: { start: tok.position, end: flagToken.end },
          });
          i += 3;
        } else {
          chips.push({
            id: `c-${i}`,
            kind: 'rated',
            raw: 'rated',
            span: { start: tok.position, end: tok.end },
          });
          i++;
        }
        continue;
      }

      if (fieldKey === 'sequel' || fieldKey === 'sequels') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({
            id: `c-${i}`,
            kind: 'sequel',
            raw: `${fieldKey} ${next.raw} ${flagLower}`,
            span: { start: tok.position, end: flagToken.end },
          });
          i += 3;
        } else {
          chips.push({
            id: `c-${i}`,
            kind: 'sequel',
            raw: fieldKey,
            span: { start: tok.position, end: tok.end },
          });
          i++;
        }
        continue;
      }
      if (fieldKey === 'no_sequels' || fieldKey === 'nosequels' || fieldKey === 'standalone') {
        chips.push({
          id: `c-${i}`,
          kind: 'sequel',
          raw: fieldKey,
          span: { start: tok.position, end: tok.end },
        });
        i++;
        continue;
      }
      if (fieldKey === 'subscriptions' || fieldKey === 'subscription' || fieldKey === 'my_subscriptions') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({
            id: `c-${i}`,
            kind: 'subscriptions',
            raw: `${fieldKey} ${next.raw} ${flagLower}`,
            span: { start: tok.position, end: flagToken.end },
          });
          i += 3;
        } else {
          chips.push({
            id: `c-${i}`,
            kind: 'subscriptions',
            raw: fieldKey,
            span: { start: tok.position, end: tok.end },
          });
          i++;
        }
        continue;
      }

      const startIdx = i;
      const maxWords = 4;
      let matchedLen = 1;
      let matchedKind: ChipKind | null = null;
      for (let len = 2; len <= maxWords && i + len - 1 < tokens.length; len++) {
        const slice = tokens.slice(i, i + len);
        if (slice.some((t) => t.type !== 'WORD')) break;
        const candidateKey = normalizeKey(slice.map((t) => t.text).join(' '));
        if (typeKeys.has(candidateKey)) {
          matchedLen = len;
          matchedKind = 'mediaType';
        } else if (genreKeys.has(candidateKey)) {
          matchedLen = len;
          matchedKind = 'genre';
        }
      }
      if (matchedKind !== null) {
        const lastTok = tokens[i + matchedLen - 1];
        const phrase = tokens
          .slice(i, i + matchedLen)
          .map((t) => t.text)
          .join(' ');
        chips.push({
          id: `c-${startIdx}`,
          kind: matchedKind,
          raw: formatTerm(phrase),
          span: { start: tok.position, end: lastTok.end },
        });
        i += matchedLen;
        continue;
      }
      const singleKey = normalizeKey(tok.text);
      const kind: ChipKind = typeKeys.has(singleKey)
        ? 'mediaType'
        : genreKeys.has(singleKey)
          ? 'genre'
          : 'text';
      chips.push({
        id: `c-${startIdx}`,
        kind,
        raw: formatTerm(tok.text),
        span: { start: tok.position, end: tok.end },
      });
      i++;
      continue;
    }
    if (tok.type === 'STRING') {
      const key = normalizeKey(tok.text);
      const kind: ChipKind = typeKeys.has(key)
        ? 'mediaType'
        : genreKeys.has(key)
          ? 'genre'
          : 'text';
      chips.push({
        id: `c-${i}`,
        kind,
        raw: tok.raw,
        span: { start: tok.position, end: tok.end },
      });
      i++;
      continue;
    }

    chips.push({
      id: `c-${i}`,
      kind: 'unknown',
      raw: tok.raw,
      span: { start: tok.position, end: tok.end },
    });
    i++;
  }

  return chips;
}

export function chipsToQuery(chips: QueryChip[], flavor?: QueryFlavor): string {
  let out = '';
  for (let i = 0; i < chips.length; i++) {
    const chip = chips[i];
    const raw =
      flavor && chip.kind === 'operator' && (chip.raw === 'AND' || chip.raw === 'OR')
        ? formatOperatorLabel(chip.raw, flavor)
        : flavor && chip.kind === 'not'
          ? formatOperatorLabel('NOT', flavor)
          : chip.raw;
    const prevChip = i > 0 ? chips[i - 1] : null;
    const prevRaw = prevChip?.raw ?? null;
    if (i === 0) {
      out = raw;
    } else if (prevRaw === '(' || raw === ')') {
      out += raw;
    } else {
      out += ` ${raw}`;
    }
  }
  return out;
}

export function cleanAdjacentOperators(chips: QueryChip[]): QueryChip[] {
  let current = [...chips];
  let changed = true;

  while (changed) {
    changed = false;
    const next: QueryChip[] = [];

    for (let i = 0; i < current.length; i++) {
      const chip = current[i];
      const upcoming = current[i + 1];

      if (chip.raw === '(' && upcoming?.raw === ')') {
        i++;
        changed = true;
        continue;
      }

      if (chip.kind === 'not' && (!upcoming || upcoming.raw === ')' || upcoming.kind === 'operator')) {
        changed = true;
        continue;
      }

      if (chip.kind === 'operator') {
        const prev = next[next.length - 1];
        if (!prev || prev.kind === 'operator' || prev.kind === 'not' || prev.raw === '(') {
          changed = true;
          continue;
        }
      }

      if (chip.raw === ')' && next.length > 0 && next[next.length - 1].kind === 'operator') {
        next.pop();
        changed = true;
      }

      next.push(chip);
    }

    while (next.length > 0 && (next[next.length - 1].kind === 'operator' || next[next.length - 1].kind === 'not')) {
      next.pop();
      changed = true;
    }

    current = next;
  }

  return current;
}

function isValueEndingChip(chip: QueryChip | undefined): boolean {
  if (!chip) return false;
  return chip.kind !== 'operator' && chip.kind !== 'not' && chip.raw !== '(';
}

export function appendClauseToQuery(
  currentQuery: string,
  clauseRaw: string,
  joinOp: 'AND' | 'OR',
  metadata: FilterMetadata | null,
  flavor?: QueryFlavor,
): string {
  const chips = parseQueryChips(currentQuery, metadata);
  const next = [...chips];
  if (isValueEndingChip(next[next.length - 1])) {
    next.push({ id: nextChipId('op'), kind: 'operator', raw: joinOp });
  }
  next.push({ id: nextChipId('cl'), kind: 'unknown', raw: clauseRaw });
  return chipsToQuery(next, flavor);
}

export function toggleTermInQuery(
  currentQuery: string,
  label: string,
  kind: 'genre' | 'mediaType',
  metadata: FilterMetadata | null,
  flavor?: QueryFlavor,
): string {
  const targetKey = normalizeKey(label);
  const chips = parseQueryChips(currentQuery, metadata);
  const formatted = formatTerm(label);

  const existingIndices: number[] = [];
  chips.forEach((chip, idx) => {
    const matchesKind = chip.kind === kind || (metadata === null && chip.kind === 'unknown');
    if (matchesKind) {
      const stripped = unquote(chip.raw.replace(PREFIX_FIELD_REGEX, ''));
      if (normalizeKey(stripped) === targetKey) {
        existingIndices.push(idx);
      }
    }
  });

  if (existingIndices.length > 0) {
    const kept = chips.filter((_, idx) => !existingIndices.includes(idx));
    return chipsToQuery(cleanAdjacentOperators(kept), flavor);
  }

  return appendClauseToQuery(currentQuery, formatted, 'OR', metadata, flavor);
}

export function toggleOperatorChip(chips: QueryChip[], index: number): QueryChip[] {
  const target = chips[index];
  if (!target || target.kind !== 'operator') return chips;
  const nextRaw = target.raw === 'AND' ? 'OR' : 'AND';
  return chips.map((chip, idx) => (idx === index ? { ...chip, raw: nextRaw } : chip));
}

function isNegatedBooleanRaw(raw: string): boolean {
  const compact = raw.toLowerCase().replace(/\s+/g, '');
  return (
    compact === 'unseen' ||
    compact === 'no_sequels' ||
    compact === 'nosequels' ||
    compact === 'standalone' ||
    compact.includes('=false') ||
    compact.includes('!=true')
  );
}

export function toggleBooleanChip(chips: QueryChip[], index: number): QueryChip[] {
  const target = chips[index];
  if (!target) return chips;
  const negated = isNegatedBooleanRaw(target.raw);
  let nextRaw: string | null = null;
  if (target.kind === 'seen') {
    nextRaw = negated ? 'seen' : 'unseen';
  } else if (target.kind === 'sequel') {
    nextRaw = negated ? 'sequels' : 'no_sequels';
  } else if (target.kind === 'started') {
    nextRaw = negated ? 'started' : 'started = false';
  } else if (target.kind === 'rated') {
    nextRaw = negated ? 'rated' : 'rated = false';
  } else if (target.kind === 'subscriptions') {
    nextRaw = negated ? 'subscriptions' : 'subscriptions = false';
  }
  if (!nextRaw) return chips;
  return chips.map((chip, idx) => (idx === index ? { ...chip, raw: nextRaw } : chip));
}

export function updateChipRaw(chips: QueryChip[], index: number, nextRaw: string): QueryChip[] {
  const cleaned = nextRaw.trim();
  if (!cleaned || index < 0 || index >= chips.length) return chips;
  return chips.map((chip, idx) => (idx === index ? { ...chip, raw: cleaned } : chip));
}

export function getActiveTermsFromQuery(query: string, metadata: FilterMetadata | null): Set<string> {
  const active = new Set<string>();
  const chips = parseQueryChips(query, metadata);
  for (const chip of chips) {
    if (chip.kind === 'genre' || chip.kind === 'mediaType') {
      const stripped = unquote(chip.raw.replace(PREFIX_FIELD_REGEX, ''));
      active.add(normalizeKey(stripped));
    }
  }
  return active;
}
