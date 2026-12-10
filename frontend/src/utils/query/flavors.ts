import type { QueryFlavor } from '../../types/api';
import { tokenizeRawDetailed } from './lexer';
import type { FlavorDescriptor, QueryChip, RawToken } from './types';

export const QUERY_FLAVORS: FlavorDescriptor[] = [
  {
    id: 'NETFLIX_AND_CHILL',
    name: 'Netflix & Chill',
    tagline: 'Clean & classic boolean keywords',
    andLabel: 'AND',
    orLabel: 'OR',
    notLabel: 'NOT',
  },
  {
    id: 'MOVIE_GEEK',
    name: 'Movie Geek',
    tagline: 'Computer science operators',
    andLabel: '&&',
    orLabel: '||',
    notLabel: '!',
  },
  {
    id: 'CINEPHILE',
    name: 'Cinephile',
    tagline: 'Formal philosophy & propositional logic',
    andLabel: '\u2227',
    orLabel: '\u2228',
    notLabel: '\u00AC',
  },
  {
    id: 'VO_ENTHUSIAST',
    name: 'V.O. Enthusiast',
    tagline: 'Natural prose connectors',
    andLabel: 'and',
    orLabel: 'or',
    notLabel: 'without',
  },
];

export function getFlavorDescriptor(flavor: QueryFlavor | undefined): FlavorDescriptor {
  return QUERY_FLAVORS.find((f) => f.id === flavor) ?? QUERY_FLAVORS[0];
}

export function formatOperatorLabel(op: 'AND' | 'OR' | 'NOT', flavor: QueryFlavor | undefined): string {
  const desc = getFlavorDescriptor(flavor);
  if (op === 'AND') return desc.andLabel;
  if (op === 'OR') return desc.orLabel;
  return desc.notLabel;
}

export function formatChipLabel(chip: QueryChip, flavor: QueryFlavor | undefined): string {
  if (chip.kind === 'operator' && (chip.raw === 'AND' || chip.raw === 'OR')) {
    return formatOperatorLabel(chip.raw, flavor);
  }
  if (chip.kind === 'not') {
    return formatOperatorLabel('NOT', flavor);
  }
  return chip.raw;
}

export function formatQueryInFlavor(query: string, flavor: QueryFlavor | undefined): string {
  if (!query.trim()) return query;
  const { tokens, error } = tokenizeRawDetailed(query);
  if (error) return query;

  let out = '';
  let lastIndex = 0;
  for (const tok of tokens) {
    if (tok.type === 'EOF') break;
    if (tok.type === 'AND' || tok.type === 'OR' || tok.type === 'NOT') {
      out += query.slice(lastIndex, tok.position);
      out += formatOperatorLabel(tok.type, flavor);
      lastIndex = tok.end;
    }
  }
  out += query.slice(lastIndex);
  return out;
}

export interface CaretEditResult {
  nextQuery: string;
  cursorStart: number;
  cursorEnd: number;
}

function clampOffset(offset: number, length: number): number {
  return Math.max(0, Math.min(offset, length));
}

function getAdjacentNonSpaceTokens(query: string, start: number, end: number): {
  prevTok: RawToken | undefined;
  nextTok: RawToken | undefined;
} {
  const { tokens } = tokenizeRawDetailed(query);
  let prevTok: RawToken | undefined;
  let nextTok: RawToken | undefined;
  for (const tok of tokens) {
    if (tok.type === 'EOF') break;
    if (tok.end <= start) {
      prevTok = tok;
    } else if (tok.position >= end && !nextTok) {
      nextTok = tok;
    }
  }
  return { prevTok, nextTok };
}

function isValueEndingToken(tok: RawToken | undefined): boolean {
  if (!tok) return false;
  return tok.type !== 'AND' && tok.type !== 'OR' && tok.type !== 'NOT' && tok.type !== 'LPAREN';
}

function isValueStartingToken(tok: RawToken | undefined): boolean {
  if (!tok) return false;
  return tok.type !== 'AND' && tok.type !== 'OR' && tok.type !== 'RPAREN';
}

export function insertTokenAtSelection(
  query: string,
  selectionStart: number,
  selectionEnd: number,
  rawToken: string,
  flavor: QueryFlavor | undefined,
): CaretEditResult {
  const start = clampOffset(selectionStart, query.length);
  const end = clampOffset(Math.max(selectionStart, selectionEnd), query.length);
  const before = query.slice(0, start);
  const selected = query.slice(start, end);
  const after = query.slice(end);

  if ((rawToken === '(' || rawToken === 'WRAP_PARENS') && selected.trim().length > 0) {
    const inner = selected.trim();
    const needsLeadingSpace = before.length > 0 && !/[\s(]$/.test(before);
    const needsTrailingSpace = after.length > 0 && !/^[\s)]/.test(after);
    const wrapped = `${needsLeadingSpace ? ' ' : ''}(${inner})${needsTrailingSpace ? ' ' : ''}`;
    const nextQuery = `${before}${wrapped}${after}`;
    const innerStart = before.length + (needsLeadingSpace ? 1 : 0);
    return {
      nextQuery,
      cursorStart: innerStart,
      cursorEnd: innerStart + inner.length + 2,
    };
  }

  if (rawToken === 'WRAP_PARENS') {
    const needsLeadingSpace = before.length > 0 && !/[\s(]$/.test(before);
    const needsTrailingSpace = after.length > 0 && !/^[\s)]/.test(after);
    const inserted = `${needsLeadingSpace ? ' ' : ''}()${needsTrailingSpace ? ' ' : ''}`;
    const nextQuery = `${before}${inserted}${after}`;
    const insidePos = before.length + (needsLeadingSpace ? 1 : 0) + 1;
    return { nextQuery, cursorStart: insidePos, cursorEnd: insidePos };
  }

  const displayToken =
    rawToken === 'AND' || rawToken === 'OR' || rawToken === 'NOT'
      ? formatOperatorLabel(rawToken, flavor)
      : rawToken;

  if (displayToken === ')') {
    const trimmedBefore = before.replace(/[ \t]+$/, '');
    const needsTrailingSpace = after.length > 0 && !/^[\s)]/.test(after);
    const nextQuery = `${trimmedBefore})${needsTrailingSpace ? ' ' : ''}${after}`;
    const pos = trimmedBefore.length + 1 + (needsTrailingSpace ? 1 : 0);
    return { nextQuery, cursorStart: pos, cursorEnd: pos };
  }

  const needsLeadingSpace =
    before.length > 0 && !/[\s(]$/.test(before);
  const needsTrailingSpace =
    displayToken !== '(' && after.length > 0 && !/^[\s)]/.test(after);

  const insertion = `${needsLeadingSpace ? ' ' : ''}${displayToken}${needsTrailingSpace ? ' ' : ''}`;
  const nextQuery = `${before}${insertion}${after}`;
  const cursor = before.length + insertion.length;
  return { nextQuery, cursorStart: cursor, cursorEnd: cursor };
}

export function insertClauseAtSelection(
  query: string,
  selectionStart: number,
  selectionEnd: number,
  clauseRaw: string,
  flavor: QueryFlavor | undefined,
  joinOp: 'AND' | 'OR' = 'AND',
): CaretEditResult {
  const start = clampOffset(selectionStart, query.length);
  const end = clampOffset(Math.max(selectionStart, selectionEnd), query.length);
  const before = query.slice(0, start);
  const after = query.slice(end);

  const { prevTok, nextTok } = getAdjacentNonSpaceTokens(query, start, end);
  const joinLabel = formatOperatorLabel(joinOp, flavor);

  const prefixOp = isValueEndingToken(prevTok) ? `${joinLabel} ` : '';
  const suffixOp = isValueStartingToken(nextTok) ? ` ${joinLabel}` : '';
  const core = `${prefixOp}${clauseRaw}${suffixOp}`;

  const needsLeadingSpace = before.length > 0 && !/[\s(]$/.test(before);
  const needsTrailingSpace = after.length > 0 && !/^[\s)]/.test(after);
  const insertion = `${needsLeadingSpace ? ' ' : ''}${core}${needsTrailingSpace ? ' ' : ''}`;
  const nextQuery = `${before}${insertion}${after}`;
  const cursor = before.length + insertion.length;
  return { nextQuery, cursorStart: cursor, cursorEnd: cursor };
}
