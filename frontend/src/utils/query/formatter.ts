import type { Locale } from '../../i18n/types';
import type { FilterMetadata } from '../../types/api';
import { parseQueryChips } from './chips';
import { unquote } from './lexer';
import { PREFIX_FIELD_REGEX, type QueryChip } from './types';

interface PreviewStrings {
  prefix: string;
  and: string;
  or: string;
  not: string;
  is: string;
  matches: string;
  ops: {
    gte: string;
    lte: string;
    gt: string;
    lt: string;
    neq: string;
    eq: string;
  };
  flags: {
    seen: string;
    unseen: string;
    started: string;
    notStarted: string;
    rated: string;
    notRated: string;
    sequels: string;
    noSequels: string;
    subscriptions: string;
    noSubscriptions: string;
  };
  numericFields: Record<string, string>;
  textFields: Record<string, string>;
}

const PREVIEW_STRINGS: Record<Locale, PreviewStrings> = {
  en: {
    prefix: 'Titles where',
    and: 'and',
    or: 'or',
    not: 'not',
    is: 'is',
    matches: 'matches',
    ops: {
      gte: 'at least',
      lte: 'at most',
      gt: 'above',
      lt: 'under',
      neq: 'not',
      eq: 'exactly',
    },
    flags: {
      seen: 'seen',
      unseen: 'unseen',
      started: 'started',
      notStarted: 'not started',
      rated: 'rated',
      notRated: 'not rated',
      sequels: 'sequels only',
      noSequels: 'no sequels',
      subscriptions: 'on my subscriptions',
      noSubscriptions: 'not on my subscriptions',
    },
    numericFields: {
      rating: 'rating',
      imdb: 'IMDb rating',
      tmdb: 'TMDB rating',
      rt: 'Rotten Tomatoes',
      mc: 'Metacritic',
      app_rating: 'app rating',
      popularity: 'popularity',
      year: 'release year',
      seasons: 'seasons',
      episodes: 'episodes',
    },
    textFields: {
      director: 'director',
      title: 'title',
      keyword: 'keyword',
      person: 'person',
      actor: 'actor',
      writer: 'writer',
      composer: 'composer',
      dop: 'cinematographer',
      creator: 'creator',
      studio: 'studio',
      tag: 'tag',
      provider: 'provider',
      country: 'country',
      lang: 'language',
      cert: 'certification',
      status: 'status',
      awards: 'awards',
    },
  },
  ca: {
    prefix: 'Títols on',
    and: 'i',
    or: 'o',
    not: 'no',
    is: 'és',
    matches: 'coincideix amb',
    ops: {
      gte: 'com a mínim',
      lte: 'com a màxim',
      gt: 'més de',
      lt: 'menys de',
      neq: 'no és',
      eq: 'exactament',
    },
    flags: {
      seen: 'vistos',
      unseen: 'no vistos',
      started: 'començats',
      notStarted: 'no començats',
      rated: 'valorats',
      notRated: 'sense valorar',
      sequels: 'només seqüeles',
      noSequels: 'sense seqüeles',
      subscriptions: 'a les meves subscripcions',
      noSubscriptions: 'fora de les meves subscripcions',
    },
    numericFields: {
      rating: 'puntuació',
      imdb: 'puntuació IMDb',
      tmdb: 'puntuació TMDB',
      rt: 'Rotten Tomatoes',
      mc: 'Metacritic',
      app_rating: 'puntuació de l’app',
      popularity: 'popularitat',
      year: 'any d’estrena',
      seasons: 'temporades',
      episodes: 'episodis',
    },
    textFields: {
      director: 'direcció',
      title: 'títol',
      keyword: 'paraula clau',
      person: 'persona',
      actor: 'repartiment',
      writer: 'guió',
      composer: 'música',
      dop: 'fotografia',
      creator: 'creació',
      studio: 'estudi',
      tag: 'etiqueta',
      provider: 'plataforma',
      country: 'país',
      lang: 'idioma',
      cert: 'classificació',
      status: 'estat',
      awards: 'premis',
    },
  },
};

function isNegatedFlag(raw: string): boolean {
  const lower = raw.toLowerCase().replace(/\s+/g, '');
  return (
    lower.includes('=false') ||
    lower.includes('!=true') ||
    lower === 'unseen' ||
    lower === 'no_sequels' ||
    lower === 'nosequels' ||
    lower === 'standalone'
  );
}

function formatComparison(raw: string, locale: Locale): string {
  const match = raw.match(/^([a-zA-Z_]+)\s*(<=|>=|!=|<>|==|<|>|=)\s*(.+)$/);
  if (!match) return raw;
  const [, fieldRaw, op, val] = match;
  const field = fieldRaw.toLowerCase();
  const s = PREVIEW_STRINGS[locale];
  const opText =
    op === '>='
      ? s.ops.gte
      : op === '<='
        ? s.ops.lte
        : op === '>'
          ? s.ops.gt
          : op === '<'
            ? s.ops.lt
            : op === '!=' || op === '<>'
              ? s.ops.neq
              : s.ops.eq;

  if (field.startsWith('runtime') || field === 'duration' || field === 'mins') {
    return locale === 'ca'
      ? `la durada és ${opText} ${val} min`
      : `runtime ${s.is} ${opText} ${val} min`;
  }
  if (field.startsWith('vote') || field === 'num_votes' || field === 'numvotes') {
    const formattedVotes = Number(val).toLocaleString();
    return locale === 'ca'
      ? `${opText} ${formattedVotes} vots`
      : `${opText} ${formattedVotes} votes`;
  }
  const fieldLabel = s.numericFields[field] ?? field;
  const suffix = field === 'rt' || field === 'mc' ? '%' : '';
  return `${fieldLabel} ${s.is} ${opText} ${val}${suffix}`;
}

function stripTermPrefix(raw: string): string {
  return unquote(raw.replace(PREFIX_FIELD_REGEX, ''));
}

export function chipsToPlainEnglishPreview(chips: QueryChip[], locale: Locale = 'en'): string {
  if (chips.length === 0) return '';

  const s = PREVIEW_STRINGS[locale];
  const parts: string[] = [];
  for (let i = 0; i < chips.length; i++) {
    const chip = chips[i];
    const next = chips[i + 1];
    if (chip.kind === 'operator') {
      parts.push(chip.raw === 'AND' ? s.and : s.or);
    } else if (chip.kind === 'not') {
      if (next && (next.kind === 'genre' || next.kind === 'mediaType')) {
        parts.push(`${s.not} ${stripTermPrefix(next.raw)}`);
        i++;
      } else {
        parts.push(s.not);
      }
    } else if (chip.kind === 'paren') {
      parts.push(chip.raw);
    } else if (chip.kind === 'genre' || chip.kind === 'mediaType') {
      parts.push(`${s.is} ${stripTermPrefix(chip.raw)}`);
    } else if (chip.kind === 'comparison') {
      parts.push(formatComparison(chip.raw, locale));
    } else if (chip.kind === 'text') {
      const colonIdx = chip.raw.indexOf(':');
      if (colonIdx > 0) {
        const field = chip.raw.slice(0, colonIdx).toLowerCase();
        const fieldLabel = s.textFields[field] ?? field;
        const val = unquote(chip.raw.slice(colonIdx + 1));
        parts.push(`${fieldLabel} ${s.matches} "${val}"`);
      } else {
        parts.push(`${s.matches} "${unquote(chip.raw)}"`);
      }
    } else if (chip.kind === 'seen') {
      parts.push(isNegatedFlag(chip.raw) ? s.flags.unseen : s.flags.seen);
    } else if (chip.kind === 'started') {
      parts.push(isNegatedFlag(chip.raw) ? s.flags.notStarted : s.flags.started);
    } else if (chip.kind === 'rated') {
      parts.push(isNegatedFlag(chip.raw) ? s.flags.notRated : s.flags.rated);
    } else if (chip.kind === 'sequel') {
      parts.push(isNegatedFlag(chip.raw) ? s.flags.noSequels : s.flags.sequels);
    } else if (chip.kind === 'subscriptions') {
      parts.push(isNegatedFlag(chip.raw) ? s.flags.noSubscriptions : s.flags.subscriptions);
    } else {
      parts.push(unquote(chip.raw));
    }
  }

  const joined = parts.join(' ').replace(/\(\s+/g, '(').replace(/\s+\)/g, ')');
  return `${s.prefix} ${joined}`;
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
