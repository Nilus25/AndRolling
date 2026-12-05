import type { FilterMetadata } from '../../types/api';
import { buildLookupSets, formatTerm, normalizeKey, tokenizeRaw, unquote } from './lexer';
import {
  MEDIA_TYPE_FIELD_NAMES,
  NUMERIC_FIELDS,
  PREFIX_FIELD_REGEX,
  TEXT_FIELDS,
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
): { rawValue: string; nextIndex: number } | null {
  const first = tokens[startIndex];
  if (!first) return null;
  if (first.type === 'STRING') {
    return { rawValue: first.raw, nextIndex: startIndex + 1 };
  }
  if (first.type !== 'WORD') {
    return null;
  }
  const words: string[] = [first.text];
  let idx = startIndex + 1;
  while (idx < tokens.length && tokens[idx].type === 'WORD') {
    words.push(tokens[idx].text);
    idx++;
  }
  return { rawValue: formatTerm(words.join(' ')), nextIndex: idx };
}

export function parseQueryChips(query: string, metadata: FilterMetadata | null): QueryChip[] {
  const trimmed = query.trim();
  if (!trimmed) return [];
  const { tokens, error } = tokenizeRaw(trimmed);
  if (error) {
    return [{ id: 'raw-0', kind: 'unknown', raw: trimmed }];
  }

  const { genreKeys, typeKeys } = buildLookupSets(metadata);
  const chips: QueryChip[] = [];
  let i = 0;

  while (i < tokens.length && tokens[i].type !== 'EOF') {
    const tok = tokens[i];
    const next = tokens[i + 1];

    if (tok.type === 'AND' || tok.type === 'OR') {
      chips.push({ id: `c-${i}`, kind: 'operator', raw: tok.type });
      i++;
      continue;
    }
    if (tok.type === 'NOT') {
      chips.push({ id: `c-${i}`, kind: 'not', raw: 'NOT' });
      i++;
      continue;
    }
    if (tok.type === 'LPAREN' || tok.type === 'RPAREN') {
      chips.push({ id: `c-${i}`, kind: 'paren', raw: tok.raw });
      i++;
      continue;
    }
    if (tok.type === 'WORD') {
      const lower = tok.text.toLowerCase();
      if (NUMERIC_FIELDS.has(lower) && next?.type === 'COMP' && tokens[i + 2]?.type === 'NUMBER') {
        chips.push({
          id: `c-${i}`,
          kind: 'comparison',
          raw: `${tok.text} ${next.raw} ${tokens[i + 2].raw}`,
        });
        i += 3;
        continue;
      }
      if (TEXT_FIELDS.has(lower) && isAssignmentToken(next) && isTextValueToken(tokens[i + 2])) {
        chips.push({
          id: `c-${i}`,
          kind: 'text',
          raw: `${tok.text}:${tokens[i + 2].raw}`,
        });
        i += 3;
        continue;
      }
      if ((lower === 'genre' || MEDIA_TYPE_FIELD_NAMES.has(lower)) && isAssignmentToken(next)) {
        const consumed = consumePhraseFrom(tokens, i + 2);
        if (consumed) {
          const isGenre = lower === 'genre';
          chips.push({
            id: `c-${i}`,
            kind: isGenre ? 'genre' : 'mediaType',
            raw: `${tok.text}:${consumed.rawValue}`,
          });
          i = consumed.nextIndex;
          continue;
        }
      }
      if (lower === 'seen') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({ id: `c-${i}`, kind: 'seen', raw: `seen ${next.raw} ${flagLower}` });
          i += 3;
        } else {
          chips.push({ id: `c-${i}`, kind: 'seen', raw: 'seen' });
          i++;
        }
        continue;
      }
      if (lower === 'unseen') {
        chips.push({ id: `c-${i}`, kind: 'seen', raw: 'unseen' });
        i++;
        continue;
      }
      if (lower === 'started') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({ id: `c-${i}`, kind: 'started', raw: `started ${next.raw} ${flagLower}` });
          i += 3;
        } else {
          chips.push({ id: `c-${i}`, kind: 'started', raw: 'started' });
          i++;
        }
        continue;
      }
      if (lower === 'rated') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({ id: `c-${i}`, kind: 'rated', raw: `rated ${next.raw} ${flagLower}` });
          i += 3;
        } else {
          chips.push({ id: `c-${i}`, kind: 'rated', raw: 'rated' });
          i++;
        }
        continue;
      }

      if (lower === 'sequel' || lower === 'sequels') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({ id: `c-${i}`, kind: 'sequel', raw: `${lower} ${next.raw} ${flagLower}` });
          i += 3;
        } else {
          chips.push({ id: `c-${i}`, kind: 'sequel', raw: lower });
          i++;
        }
        continue;
      }
      if (lower === 'no_sequels' || lower === 'nosequels' || lower === 'standalone') {
        chips.push({ id: `c-${i}`, kind: 'sequel', raw: lower });
        i++;
        continue;
      }
      if (lower === 'subscriptions' || lower === 'subscription' || lower === 'my_subscriptions') {
        const flagToken = tokens[i + 2];
        const flagLower = flagToken?.text.toLowerCase();
        if (
          next?.type === 'COMP' &&
          (next.text === '=' || next.text === '==' || next.text === '!=') &&
          flagToken?.type === 'WORD' &&
          (flagLower === 'true' || flagLower === 'false')
        ) {
          chips.push({ id: `c-${i}`, kind: 'subscriptions', raw: `${lower} ${next.raw} ${flagLower}` });
          i += 3;
        } else {
          chips.push({ id: `c-${i}`, kind: 'subscriptions', raw: lower });
          i++;
        }
        continue;
      }

      const startIdx = i;
      const words: string[] = [tok.text];
      i++;
      while (i < tokens.length && tokens[i].type === 'WORD') {
        words.push(tokens[i].text);
        i++;
      }
      const phrase = words.join(' ');
      const key = normalizeKey(phrase);
      const kind: ChipKind = typeKeys.has(key)
        ? 'mediaType'
        : genreKeys.has(key)
          ? 'genre'
          : 'text';
      chips.push({ id: `c-${startIdx}`, kind, raw: formatTerm(phrase) });
      continue;
    }
    if (tok.type === 'STRING') {
      const key = normalizeKey(tok.text);
      const kind: ChipKind = typeKeys.has(key)
        ? 'mediaType'
        : genreKeys.has(key)
          ? 'genre'
          : 'text';
      chips.push({ id: `c-${i}`, kind, raw: tok.raw });
      i++;
      continue;
    }

    chips.push({ id: `c-${i}`, kind: 'unknown', raw: tok.raw });
    i++;
  }

  return chips;
}

export function chipsToQuery(chips: QueryChip[]): string {
  let out = '';
  for (let i = 0; i < chips.length; i++) {
    const raw = chips[i].raw;
    const prev = i > 0 ? chips[i - 1].raw : null;
    if (i === 0) {
      out = raw;
    } else if (prev === '(' || raw === ')') {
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
): string {
  const chips = parseQueryChips(currentQuery, metadata);
  const next = [...chips];
  if (isValueEndingChip(next[next.length - 1])) {
    next.push({ id: nextChipId('op'), kind: 'operator', raw: joinOp });
  }
  next.push({ id: nextChipId('cl'), kind: 'unknown', raw: clauseRaw });
  return chipsToQuery(next);
}

export function toggleTermInQuery(
  currentQuery: string,
  label: string,
  kind: 'genre' | 'mediaType',
  metadata: FilterMetadata | null,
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
    return chipsToQuery(cleanAdjacentOperators(kept));
  }

  return appendClauseToQuery(currentQuery, formatted, 'OR', metadata);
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
