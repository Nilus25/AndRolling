import type { Locale } from '../../i18n/types';
import type { FilterMetadata } from '../../types/api';
import { buildLookupSets, normalizeKey, tokenizeRawDetailed } from './lexer';
import {
  MAX_QUERY_DEPTH,
  MAX_QUERY_LENGTH,
  MAX_QUERY_PREDICATES,
  MAX_QUERY_TOKENS,
  MEDIA_TYPE_FIELD_NAMES,
  NUMERIC_FIELDS,
  TEXT_FIELDS,
  normalizeFieldKey,
  type QueryErrorCode,
  type QueryValidationDetail,
  type QueryValidationResult,
  type RawToken,
} from './types';

function isAssignmentToken(token: RawToken): boolean {
  return token.type === 'COLON' || token.text === '=' || token.text === '==';
}

function formatErrorMessage(
  code: QueryErrorCode,
  locale: Locale,
  params?: { token?: string; op?: string },
): string {
  const tok = params?.token ?? '';
  const op = params?.op ?? '';
  if (locale === 'ca') {
    switch (code) {
      case 'MAX_LENGTH':
        return `La consulta supera el màxim de ${MAX_QUERY_LENGTH} caràcters.`;
      case 'MAX_TOKENS':
        return `La consulta supera el límit de ${MAX_QUERY_TOKENS} elements.`;
      case 'UNTERMINATED_QUOTE':
        return 'Falten les cometes de tancament.';
      case 'UNEXPECTED_CHAR':
        return `Caràcter no vàlid "${tok}".`;
      case 'MAX_DEPTH':
        return `Massa nivells de parèntesis o negacions (màxim ${MAX_QUERY_DEPTH}).`;
      case 'MISSING_RPAREN':
        return 'Falta el parèntesi de tancament ")".';
      case 'MAX_PREDICATES':
        return `La consulta supera el màxim de ${MAX_QUERY_PREDICATES} condicions.`;
      case 'EMPTY_TERM':
        return 'El terme de cerca no pot estar buit.';
      case 'EXPECTED_NUMBER':
        return op ? `Cal un número després de "${op}".` : 'Cal un número després de l’operador.';
      case 'EXPECTED_TEXT':
        return 'Cal un valor de text després dels dos punts.';
      case 'EMPTY_VALUE':
        return 'El valor de cerca no pot estar buit.';
      case 'EXPECTED_VALUE':
        return 'Falta un valor després del camp.';
      case 'UNKNOWN_GENRE':
        return `Gènere desconegut: "${tok}".`;
      case 'UNKNOWN_MEDIA_TYPE':
        return `Tipus de contingut desconegut: "${tok}".`;
      case 'EXPECTED_BOOLEAN':
        return 'Només es permet "true" o "false".';
      case 'UNEXPECTED_END':
        return op
          ? `La consulta acaba de cop després de "${op}" — afegeix una altra condició.`
          : 'La consulta està incompleta.';
      case 'UNEXPECTED_TOKEN':
        return tok === ')'
          ? 'Hi ha un parèntesi de tancament ")" sense obertura.'
          : `No s’esperava "${tok}" aquí.`;
    }
  }

  switch (code) {
    case 'MAX_LENGTH':
      return `Query exceeds the ${MAX_QUERY_LENGTH}-character limit.`;
    case 'MAX_TOKENS':
      return `Query exceeds the ${MAX_QUERY_TOKENS}-token limit.`;
    case 'UNTERMINATED_QUOTE':
      return 'Missing closing quote.';
    case 'UNEXPECTED_CHAR':
      return `Unexpected character "${tok}".`;
    case 'MAX_DEPTH':
      return `Too many nested groups or negations (max ${MAX_QUERY_DEPTH}).`;
    case 'MISSING_RPAREN':
      return 'Missing closing ")".';
    case 'MAX_PREDICATES':
      return `Query exceeds the ${MAX_QUERY_PREDICATES}-condition limit.`;
    case 'EMPTY_TERM':
      return 'Search term cannot be empty.';
    case 'EXPECTED_NUMBER':
      return op ? `Expected a number after "${op}".` : 'Expected a number after the comparator.';
    case 'EXPECTED_TEXT':
      return 'Expected a value after the field separator.';
    case 'EMPTY_VALUE':
      return 'Search value cannot be empty.';
    case 'EXPECTED_VALUE':
      return 'Expected a value for this field.';
    case 'UNKNOWN_GENRE':
      return `Unknown genre "${tok}".`;
    case 'UNKNOWN_MEDIA_TYPE':
      return `Unknown media type "${tok}".`;
    case 'EXPECTED_BOOLEAN':
      return 'Expected "true" or "false".';
    case 'UNEXPECTED_END':
      return op
        ? `Query ends unexpectedly after "${op}" — add another condition.`
        : 'Query is incomplete.';
    case 'UNEXPECTED_TOKEN':
      return tok === ')'
        ? 'Closing ")" has no matching opening "(".'
        : `Unexpected "${tok}" here.`;
  }
}

export function validateQuerySyntaxDetailed(
  query: string,
  metadata: FilterMetadata | null,
  locale: Locale = 'en',
): QueryValidationDetail {
  if (!query.trim()) {
    return { valid: true, error: null };
  }

  const lexed = tokenizeRawDetailed(query);
  if (lexed.error) {
    const code = lexed.errorCode ?? 'UNEXPECTED_CHAR';
    return {
      valid: false,
      error: formatErrorMessage(code, locale, { token: lexed.errorTokenText }),
      errorCode: code,
      errorStart: lexed.errorStart,
      errorEnd: lexed.errorEnd,
    };
  }

  const tokens = lexed.tokens;
  const { genreKeys, typeKeys } = buildLookupSets(metadata);
  const checkMetadata = genreKeys.size > 0 || typeKeys.size > 0;
  let cursor = 0;
  let depth = 0;
  let predicateCount = 0;

  const cur = (): RawToken => tokens[cursor];
  const prev = (): RawToken | undefined => (cursor > 0 ? tokens[cursor - 1] : undefined);
  const peek = (): RawToken => tokens[Math.min(cursor + 1, tokens.length - 1)];
  const adv = (): void => {
    if (cursor < tokens.length - 1) cursor++;
  };

  const fail = (
    errorCode: QueryErrorCode,
    start: number,
    end: number,
    params?: { token?: string; op?: string },
  ): QueryValidationDetail => ({
    valid: false,
    error: formatErrorMessage(errorCode, locale, params),
    errorCode,
    errorStart: Math.max(0, start),
    errorEnd: Math.max(start, end),
  });

  function parseOr(): QueryValidationDetail | null {
    const err = parseAnd();
    if (err) return err;
    while (cur().type === 'OR') {
      adv();
      const nextErr = parseAnd();
      if (nextErr) return nextErr;
    }
    return null;
  }

  function parseAnd(): QueryValidationDetail | null {
    const err = parseNot();
    if (err) return err;
    while (cur().type === 'AND') {
      adv();
      const nextErr = parseNot();
      if (nextErr) return nextErr;
    }
    return null;
  }

  function parseNot(): QueryValidationDetail | null {
    if (cur().type === 'NOT') {
      const notTok = cur();
      depth++;
      if (depth > MAX_QUERY_DEPTH) {
        return fail('MAX_DEPTH', notTok.position, notTok.end);
      }
      adv();
      const err = parseNot();
      depth--;
      return err;
    }
    return parsePrimary();
  }

  function readPhrase(): { phrase: string; start: number; end: number } | null {
    if (cur().type === 'STRING') {
      const tok = cur();
      adv();
      return { phrase: tok.text, start: tok.position, end: tok.end };
    }
    if (cur().type !== 'WORD') return null;
    const start = cur().position;
    let end = cur().end;
    const parts: string[] = [cur().text];
    adv();
    while (cur().type === 'WORD') {
      parts.push(cur().text);
      end = cur().end;
      adv();
    }
    return { phrase: parts.join(' '), start, end };
  }

  function parsePrimary(): QueryValidationDetail | null {
    const tok = cur();
    if (tok.type === 'LPAREN') {
      depth++;
      if (depth > MAX_QUERY_DEPTH) {
        return fail('MAX_DEPTH', tok.position, tok.end);
      }
      adv();
      const err = parseOr();
      if (err) return err;
      if (cur().type !== 'RPAREN') {
        if (cur().type === 'EOF') {
          return fail('MISSING_RPAREN', tok.position, tok.end);
        }
        return fail('MISSING_RPAREN', cur().position, cur().end);
      }
      adv();
      depth--;
      return null;
    }

    if (tok.type === 'STRING') {
      predicateCount++;
      if (predicateCount > MAX_QUERY_PREDICATES) {
        return fail('MAX_PREDICATES', tok.position, tok.end);
      }
      adv();
      if (!tok.text.trim()) {
        return fail('EMPTY_TERM', tok.position, tok.end);
      }
      return null;
    }

    if (tok.type === 'WORD') {
      predicateCount++;
      if (predicateCount > MAX_QUERY_PREDICATES) {
        return fail('MAX_PREDICATES', tok.position, tok.end);
      }
      const fieldKey = normalizeFieldKey(tok.text);
      if (NUMERIC_FIELDS.has(fieldKey) && peek().type === 'COMP') {
        adv();
        const opTok = cur();
        adv();
        if (cur().type !== 'NUMBER') {
          const target = cur().type === 'EOF' ? opTok : cur();
          return fail('EXPECTED_NUMBER', target.position, target.end, { op: opTok.raw });
        }
        adv();
        return null;
      }
      if (TEXT_FIELDS.has(fieldKey) && isAssignmentToken(peek())) {
        adv();
        const sepTok = cur();
        adv();
        if (cur().type !== 'STRING' && cur().type !== 'WORD' && cur().type !== 'NUMBER') {
          const target = cur().type === 'EOF' ? sepTok : cur();
          return fail('EXPECTED_TEXT', target.position, target.end);
        }
        if (!cur().text.trim()) {
          return fail('EMPTY_VALUE', cur().position, cur().end);
        }
        adv();
        return null;
      }
      if ((fieldKey === 'genre' || MEDIA_TYPE_FIELD_NAMES.has(fieldKey)) && isAssignmentToken(peek())) {
        const isGenre = fieldKey === 'genre';
        adv();
        const sepTok = cur();
        adv();
        const consumed = readPhrase();
        if (!consumed) {
          const target = cur().type === 'EOF' ? sepTok : cur();
          return fail('EXPECTED_VALUE', target.position, target.end);
        }
        const key = normalizeKey(consumed.phrase);
        if (checkMetadata) {
          if (isGenre && !genreKeys.has(key)) {
            return fail('UNKNOWN_GENRE', consumed.start, consumed.end, { token: consumed.phrase });
          }
          if (!isGenre && !typeKeys.has(key)) {
            return fail('UNKNOWN_MEDIA_TYPE', consumed.start, consumed.end, {
              token: consumed.phrase,
            });
          }
        }
        return null;
      }
      if (
        fieldKey === 'seen' ||
        fieldKey === 'started' ||
        fieldKey === 'rated' ||
        fieldKey === 'sequel' ||
        fieldKey === 'sequels' ||
        fieldKey === 'subscriptions' ||
        fieldKey === 'subscription' ||
        fieldKey === 'my_subscriptions'
      ) {
        adv();
        if (cur().type === 'COMP' && (cur().text === '=' || cur().text === '==' || cur().text === '!=')) {
          const opTok = cur();
          adv();
          const v = cur().text.toLowerCase();
          if (cur().type !== 'WORD' || (v !== 'true' && v !== 'false')) {
            const target = cur().type === 'EOF' ? opTok : cur();
            return fail('EXPECTED_BOOLEAN', target.position, target.end);
          }
          adv();
        }
        return null;
      }
      if (
        fieldKey === 'unseen' ||
        fieldKey === 'no_sequels' ||
        fieldKey === 'nosequels' ||
        fieldKey === 'standalone'
      ) {
        adv();
        return null;
      }

      const consumed = readPhrase();
      if (!consumed) {
        return fail('UNEXPECTED_TOKEN', tok.position, tok.end, { token: tok.raw });
      }
      return null;
    }

    if (tok.type === 'EOF') {
      const last = prev();
      if (last && (last.type === 'AND' || last.type === 'OR' || last.type === 'NOT')) {
        return fail('UNEXPECTED_END', last.position, last.end, { op: last.raw });
      }
      return fail('UNEXPECTED_END', tok.position, tok.end);
    }
    return fail('UNEXPECTED_TOKEN', tok.position, tok.end, { token: tok.raw });
  }

  const err = parseOr();
  if (err) {
    return err;
  }
  if (cur().type !== 'EOF') {
    const extra = cur();
    return fail('UNEXPECTED_TOKEN', extra.position, extra.end, { token: extra.raw });
  }
  return { valid: true, error: null };
}

export function validateQuerySyntax(
  query: string,
  metadata: FilterMetadata | null,
): QueryValidationResult {
  const detail = validateQuerySyntaxDetailed(query, metadata, 'en');
  return { valid: detail.valid, error: detail.error };
}
