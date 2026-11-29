import type { FilterMetadata } from '../../types/api';
import { MAX_QUERY_LENGTH, MAX_QUERY_TOKENS, type RawToken } from './types';

export function normalizeKey(raw: string): string {
  return raw.toLowerCase().replace(/[^a-z0-9]/g, '');
}

export function formatTerm(label: string): string {
  return /\s/.test(label) ? `"${label}"` : label;
}

export function unquote(raw: string): string {
  return raw.replace(/^["']|["']$/g, '');
}

export function buildLookupSets(metadata: FilterMetadata | null): {
  genreKeys: Set<string>;
  typeKeys: Set<string>;
} {
  const genreKeys = new Set((metadata?.genres ?? []).map(normalizeKey));
  const typeKeys = new Set((metadata?.mediaTypes ?? []).map(normalizeKey));
  return { genreKeys, typeKeys };
}

export function tokenizeRaw(input: string): { tokens: RawToken[]; error: string | null } {
  if (input.length > MAX_QUERY_LENGTH) {
    return { tokens: [], error: `Query exceeds maximum length of ${MAX_QUERY_LENGTH} characters` };
  }

  const tokens: RawToken[] = [];
  let i = 0;
  const len = input.length;

  while (i < len) {
    const c = input[i];
    if (/\s/.test(c)) {
      i++;
      continue;
    }
    if (tokens.length >= MAX_QUERY_TOKENS) {
      return { tokens: [], error: `Query exceeds maximum token limit of ${MAX_QUERY_TOKENS}` };
    }

    if (c === '(') {
      tokens.push({ type: 'LPAREN', text: '(', raw: '(', position: i });
      i++;
    } else if (c === ')') {
      tokens.push({ type: 'RPAREN', text: ')', raw: ')', position: i });
      i++;
    } else if (c === ':') {
      tokens.push({ type: 'COLON', text: ':', raw: ':', position: i });
      i++;
    } else if (c === '<') {
      if (input[i + 1] === '=' || input[i + 1] === '>') {
        const s = input.slice(i, i + 2);
        tokens.push({ type: 'COMP', text: s, raw: s, position: i });
        i += 2;
      } else {
        tokens.push({ type: 'COMP', text: '<', raw: '<', position: i });
        i++;
      }
    } else if (c === '>') {
      if (input[i + 1] === '=') {
        tokens.push({ type: 'COMP', text: '>=', raw: '>=', position: i });
        i += 2;
      } else {
        tokens.push({ type: 'COMP', text: '>', raw: '>', position: i });
        i++;
      }
    } else if (c === '=') {
      if (input[i + 1] === '=') {
        tokens.push({ type: 'COMP', text: '==', raw: '==', position: i });
        i += 2;
      } else {
        tokens.push({ type: 'COMP', text: '=', raw: '=', position: i });
        i++;
      }
    } else if (c === '!') {
      if (input[i + 1] === '=') {
        tokens.push({ type: 'COMP', text: '!=', raw: '!=', position: i });
        i += 2;
      } else {
        tokens.push({ type: 'NOT', text: 'NOT', raw: '!', position: i });
        i++;
      }
    } else if (c === '&' && input[i + 1] === '&') {
      tokens.push({ type: 'AND', text: 'AND', raw: '&&', position: i });
      i += 2;
    } else if (c === '|' && input[i + 1] === '|') {
      tokens.push({ type: 'OR', text: 'OR', raw: '||', position: i });
      i += 2;
    } else if (c === '\u2227') {
      tokens.push({ type: 'AND', text: 'AND', raw: '\u2227', position: i });
      i++;
    } else if (c === '\u2228') {
      tokens.push({ type: 'OR', text: 'OR', raw: '\u2228', position: i });
      i++;
    } else if (c === '\u00AC') {
      tokens.push({ type: 'NOT', text: 'NOT', raw: '\u00AC', position: i });
      i++;
    } else if (c === '"' || c === "'") {
      const start = i;
      const quote = c;
      i++;
      let value = '';
      let closed = false;
      while (i < len) {
        if (input[i] === '\\' && i + 1 < len) {
          value += input[i + 1];
          i += 2;
        } else if (input[i] === quote) {
          closed = true;
          i++;
          break;
        } else {
          value += input[i];
          i++;
        }
      }
      if (!closed) {
        return { tokens: [], error: `Unterminated quote at position ${start}` };
      }
      tokens.push({ type: 'STRING', text: value, raw: input.slice(start, i), position: start });
    } else if (/[0-9]/.test(c)) {
      const start = i;
      let seenDot = false;
      while (i < len) {
        if (/[0-9]/.test(input[i])) {
          i++;
        } else if (input[i] === '.' && !seenDot && i + 1 < len && /[0-9]/.test(input[i + 1])) {
          seenDot = true;
          i++;
        } else {
          break;
        }
      }
      const num = input.slice(start, i);
      tokens.push({ type: 'NUMBER', text: num, raw: num, position: start });
    } else if (/[a-zA-Z_]/.test(c)) {
      const start = i;
      while (i < len && /[a-zA-Z0-9_-]/.test(input[i])) {
        i++;
      }
      const word = input.slice(start, i);
      const upper = word.toUpperCase();
      if (upper === 'AND') {
        tokens.push({ type: 'AND', text: 'AND', raw: word, position: start });
      } else if (upper === 'OR') {
        tokens.push({ type: 'OR', text: 'OR', raw: word, position: start });
      } else if (upper === 'NOT' || upper === 'WITHOUT') {
        tokens.push({ type: 'NOT', text: 'NOT', raw: word, position: start });
      } else {
        tokens.push({ type: 'WORD', text: word, raw: word, position: start });
      }
    } else {
      return { tokens: [], error: `Unexpected character '${c}' at position ${i}` };
    }
  }

  tokens.push({ type: 'EOF', text: '', raw: '', position: len });
  return { tokens, error: null };
}
