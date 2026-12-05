import type { FilterMetadata } from '../../types/api';
import { buildLookupSets, normalizeKey, tokenizeRaw } from './lexer';
import {
  MAX_QUERY_DEPTH,
  MAX_QUERY_PREDICATES,
  MEDIA_TYPE_FIELD_NAMES,
  NUMERIC_FIELDS,
  TEXT_FIELDS,
  type QueryValidationResult,
  type RawToken,
} from './types';

function isAssignmentToken(token: RawToken): boolean {
  return token.type === 'COLON' || token.text === '=' || token.text === '==';
}

export function validateQuerySyntax(query: string, metadata: FilterMetadata | null): QueryValidationResult {
  const trimmed = query.trim();
  if (!trimmed) {
    return { valid: true, error: null };
  }

  const { tokens, error } = tokenizeRaw(trimmed);
  if (error) {
    return { valid: false, error };
  }

  const { genreKeys, typeKeys } = buildLookupSets(metadata);
  const checkMetadata = genreKeys.size > 0 || typeKeys.size > 0;
  let cursor = 0;
  let depth = 0;
  let predicateCount = 0;

  const cur = (): RawToken => tokens[cursor];
  const peek = (): RawToken => tokens[Math.min(cursor + 1, tokens.length - 1)];
  const adv = (): void => {
    if (cursor < tokens.length - 1) cursor++;
  };

  function parseOr(): string | null {
    const err = parseAnd();
    if (err) return err;
    while (cur().type === 'OR') {
      adv();
      const nextErr = parseAnd();
      if (nextErr) return nextErr;
    }
    return null;
  }

  function parseAnd(): string | null {
    const err = parseNot();
    if (err) return err;
    while (cur().type === 'AND') {
      adv();
      const nextErr = parseNot();
      if (nextErr) return nextErr;
    }
    return null;
  }

  function parseNot(): string | null {
    if (cur().type === 'NOT') {
      depth++;
      if (depth > MAX_QUERY_DEPTH) return `Nesting exceeds maximum depth of ${MAX_QUERY_DEPTH}`;
      adv();
      const err = parseNot();
      depth--;
      return err;
    }
    return parsePrimary();
  }

  function readPhrase(): string | null {
    if (cur().type === 'STRING') {
      const val = cur().text;
      adv();
      return val;
    }
    if (cur().type !== 'WORD') return null;
    const parts: string[] = [cur().text];
    adv();
    while (cur().type === 'WORD') {
      parts.push(cur().text);
      adv();
    }
    return parts.join(' ');
  }

  function parsePrimary(): string | null {
    const tok = cur();
    if (tok.type === 'LPAREN') {
      depth++;
      if (depth > MAX_QUERY_DEPTH) return `Nesting exceeds maximum depth of ${MAX_QUERY_DEPTH}`;
      adv();
      const err = parseOr();
      if (err) return err;
      if (cur().type !== 'RPAREN') {
        return `Expected closing ')' at position ${cur().position}`;
      }
      adv();
      depth--;
      return null;
    }

    if (tok.type === 'STRING') {
      predicateCount++;
      if (predicateCount > MAX_QUERY_PREDICATES) {
        return `Query exceeds maximum predicate count of ${MAX_QUERY_PREDICATES}`;
      }
      adv();
      if (!tok.text.trim()) {
        return 'Search term must not be empty';
      }
      return null;
    }

    if (tok.type === 'WORD') {
      predicateCount++;
      if (predicateCount > MAX_QUERY_PREDICATES) {
        return `Query exceeds maximum predicate count of ${MAX_QUERY_PREDICATES}`;
      }
      const lower = tok.text.toLowerCase();
      if (NUMERIC_FIELDS.has(lower) && peek().type === 'COMP') {
        adv();
        adv();
        if (cur().type !== 'NUMBER') {
          return `Expected number after comparator at position ${cur().position}`;
        }
        adv();
        return null;
      }
      if (TEXT_FIELDS.has(lower) && isAssignmentToken(peek())) {
        adv();
        adv();
        if (cur().type !== 'STRING' && cur().type !== 'WORD' && cur().type !== 'NUMBER') {
          return `Expected text value at position ${cur().position}`;
        }
        if (!cur().text.trim()) {
          return `Search value cannot be empty at position ${cur().position}`;
        }
        adv();
        return null;
      }
      if ((lower === 'genre' || MEDIA_TYPE_FIELD_NAMES.has(lower)) && isAssignmentToken(peek())) {
        const isGenre = lower === 'genre';
        adv();
        adv();
        const phrase = readPhrase();
        if (!phrase) return `Expected value at position ${cur().position}`;
        const key = normalizeKey(phrase);
        if (checkMetadata) {
          if (isGenre && !genreKeys.has(key)) return `Unknown genre "${phrase}"`;
          if (!isGenre && !typeKeys.has(key)) return `Unknown media type "${phrase}"`;
        }
        return null;
      }
      if (
        lower === 'seen' ||
        lower === 'started' ||
        lower === 'rated' ||
        lower === 'sequel' ||
        lower === 'sequels' ||
        lower === 'subscriptions' ||
        lower === 'subscription' ||
        lower === 'my_subscriptions'
      ) {
        adv();
        if (cur().type === 'COMP' && (cur().text === '=' || cur().text === '==' || cur().text === '!=')) {
          adv();
          const v = cur().text.toLowerCase();
          if (cur().type !== 'WORD' || (v !== 'true' && v !== 'false')) {
            return `Expected 'true' or 'false' at position ${cur().position}`;
          }
          adv();
        }
        return null;
      }
      if (lower === 'unseen' || lower === 'no_sequels' || lower === 'nosequels' || lower === 'standalone') {
        adv();
        return null;
      }

      const phrase = readPhrase();
      if (!phrase) return `Unexpected token at position ${tok.position}`;
      return null;
    }

    if (tok.type === 'EOF') {
      return `Unexpected end of query at position ${tok.position}`;
    }
    return `Unexpected token '${tok.raw}' at position ${tok.position}`;
  }

  const err = parseOr();
  if (err) {
    return { valid: false, error: err };
  }
  if (cur().type !== 'EOF') {
    return { valid: false, error: `Unexpected token '${cur().raw}' at position ${cur().position}` };
  }
  return { valid: true, error: null };
}
