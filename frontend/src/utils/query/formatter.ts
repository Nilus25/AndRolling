import type { FilterMetadata } from '../../types/api';
import { parseQueryChips } from './chips';
import { unquote } from './lexer';
import { PREFIX_FIELD_REGEX, type QueryChip } from './types';

function formatComparisonEnglish(raw: string): string {
  const match = raw.match(/^([a-zA-Z_]+)\s*(<=|>=|!=|<>|==|<|>|=)\s*(.+)$/);
  if (!match) return raw;
  const [, fieldRaw, op, val] = match;
  const field = fieldRaw.toLowerCase();
  const opText =
    op === '>='
      ? 'at least'
      : op === '<='
        ? 'at most'
        : op === '>'
          ? 'above'
          : op === '<'
            ? 'under'
            : op === '!=' || op === '<>'
              ? 'not'
              : 'exactly';
  if (field.startsWith('runtime') || field === 'duration' || field === 'mins') {
    return `runtime is ${opText} ${val} min`;
  }
  if (field.startsWith('vote') || field === 'num_votes' || field === 'numvotes') {
    return `${opText} ${Number(val).toLocaleString()} votes`;
  }
  return `${field} is ${opText} ${val}`;
}

function stripTermPrefix(raw: string): string {
  return unquote(raw.replace(PREFIX_FIELD_REGEX, ''));
}

export function chipsToPlainEnglishPreview(chips: QueryChip[]): string {
  if (chips.length === 0) return '';

  const parts: string[] = [];
  for (let i = 0; i < chips.length; i++) {
    const chip = chips[i];
    const next = chips[i + 1];
    if (chip.kind === 'operator') {
      parts.push(chip.raw === 'AND' ? 'and' : 'or');
    } else if (chip.kind === 'not') {
      if (next && (next.kind === 'genre' || next.kind === 'mediaType')) {
        parts.push(`not ${stripTermPrefix(next.raw)}`);
        i++;
      } else {
        parts.push('not');
      }
    } else if (chip.kind === 'paren') {
      parts.push(chip.raw);
    } else if (chip.kind === 'genre' || chip.kind === 'mediaType') {
      parts.push(`is ${stripTermPrefix(chip.raw)}`);
    } else if (chip.kind === 'comparison') {
      parts.push(formatComparisonEnglish(chip.raw));
    } else if (chip.kind === 'text') {
      const colonIdx = chip.raw.indexOf(':');
      if (colonIdx > 0) {
        const field = chip.raw.slice(0, colonIdx).toLowerCase();
        const val = unquote(chip.raw.slice(colonIdx + 1));
        parts.push(`${field} matches "${val}"`);
      } else {
        parts.push(`matches "${unquote(chip.raw)}"`);
      }
    } else if (chip.kind === 'seen') {
      parts.push(chip.raw === 'unseen' ? 'unseen' : chip.raw);
    } else if (
      chip.kind === 'started' ||
      chip.kind === 'rated' ||
      chip.kind === 'sequel' ||
      chip.kind === 'subscriptions'
    ) {
      parts.push(chip.raw);
    } else {
      parts.push(unquote(chip.raw));
    }
  }

  const joined = parts.join(' ').replace(/\(\s+/g, '(').replace(/\s+\)/g, ')');
  return `Titles where ${joined}`;
}

export function toPlainEnglishPreview(query: string, metadata: FilterMetadata | null): string {
  const trimmed = query.trim();
  if (!trimmed) return '';
  return chipsToPlainEnglishPreview(parseQueryChips(trimmed, metadata));
}
