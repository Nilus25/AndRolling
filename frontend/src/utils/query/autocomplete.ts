import { CA_GENRES, CA_MEDIA_TYPES } from '../../i18n/ca';
import type { Locale } from '../../i18n/types';
import type { FilterMetadata, QueryFlavor } from '../../types/api';
import { formatCountryName, formatLanguageName } from '../formatters';
import { formatOperatorLabel } from './flavors';
import { formatTerm, normalizeKey } from './lexer';
import {
  MEDIA_TYPE_FIELD_NAMES,
  normalizeFieldKey,
  type QueryAutocompleteSuggestion,
} from './types';

export interface AutocompleteWatchlistOption {
  id: string;
  name: string;
  ownerName?: string;
  official?: boolean;
}

export interface AutocompleteContext {
  query: string;
  cursor: number;
  metadata: FilterMetadata | null;
  flavor: QueryFlavor;
  locale: Locale;
  isGuest?: boolean;
  availableWatchlists?: readonly AutocompleteWatchlistOption[];
  includeEmpty?: boolean;
  limit?: number;
}

interface FieldDictionaryEntry {
  key: string;
  insertText: string;
  category: 'numericField' | 'textField' | 'flag';
  guestHidden?: boolean;
  en: string;
  ca: string;
}

const FIELD_DICTIONARY: readonly FieldDictionaryEntry[] = [
  { key: 'rating', insertText: 'rating >= ', category: 'numericField', en: 'Active score (0-10)', ca: 'Puntuació activa (0-10)' },
  { key: 'imdb', insertText: 'imdb >= ', category: 'numericField', en: 'IMDb rating (0-10)', ca: 'Nota d’IMDb (0-10)' },
  { key: 'tmdb', insertText: 'tmdb >= ', category: 'numericField', en: 'TMDB rating (0-10)', ca: 'Nota de TMDB (0-10)' },
  { key: 'rt', insertText: 'rt >= ', category: 'numericField', en: 'Rotten Tomatoes (%)', ca: 'Rotten Tomatoes (%)' },
  { key: 'mc', insertText: 'mc >= ', category: 'numericField', en: 'Metacritic (%)', ca: 'Metacritic (%)' },
  { key: 'app_rating', insertText: 'app_rating >= ', category: 'numericField', en: 'And... Rolling! rating', ca: 'Nota d’And... Rolling!' },
  { key: 'popularity', insertText: 'popularity >= ', category: 'numericField', en: 'TMDB popularity', ca: 'Popularitat a TMDB' },
  { key: 'year', insertText: 'year >= ', category: 'numericField', en: 'Release year', ca: 'Any d’estrena' },
  { key: 'runtime', insertText: 'runtime <= ', category: 'numericField', en: 'Runtime in minutes', ca: 'Durada en minuts' },
  { key: 'votes', insertText: 'votes >= ', category: 'numericField', en: 'Vote count', ca: 'Nombre de vots' },
  { key: 'seasons', insertText: 'seasons <= ', category: 'numericField', en: 'TV seasons', ca: 'Temporades de la sèrie' },
  { key: 'episodes', insertText: 'episodes <= ', category: 'numericField', en: 'TV episodes', ca: 'Episodis de la sèrie' },
  { key: 'director', insertText: 'director:', category: 'textField', en: 'Director name', ca: 'Nom de la direcció' },
  { key: 'actor', insertText: 'actor:', category: 'textField', en: 'Cast member', ca: 'Actor o actriu' },
  { key: 'person', insertText: 'person:', category: 'textField', en: 'Any cast or crew member', ca: 'Qualsevol persona del repartiment o equip' },
  { key: 'writer', insertText: 'writer:', category: 'textField', en: 'Screenwriter', ca: 'Guionista' },
  { key: 'composer', insertText: 'composer:', category: 'textField', en: 'Music composer', ca: 'Compositor/a' },
  { key: 'dop', insertText: 'dop:', category: 'textField', en: 'Cinematographer', ca: 'Direcció de fotografia' },
  { key: 'creator', insertText: 'creator:', category: 'textField', en: 'Series creator', ca: 'Creador/a de la sèrie' },
  { key: 'studio', insertText: 'studio:', category: 'textField', en: 'Studio or network', ca: 'Estudi o cadena' },
  { key: 'tag', insertText: 'tag:', category: 'textField', en: 'Theme or mood tag', ca: 'Etiqueta o tema' },
  { key: 'provider', insertText: 'provider:', category: 'textField', en: 'Streaming service', ca: 'Plataforma de streaming' },
  { key: 'country', insertText: 'country:', category: 'textField', en: 'Origin country (ES, US)', ca: 'País d’origen (ES, US)' },
  { key: 'lang', insertText: 'lang:', category: 'textField', en: 'Original language (en, ja)', ca: 'Idioma original (en, ja)' },
  { key: 'cert', insertText: 'cert:', category: 'textField', en: 'Age rating (PG-13, R)', ca: 'Classificació per edat (PG-13, R)' },
  { key: 'status', insertText: 'status:', category: 'textField', en: 'Series status (Ended)', ca: 'Estat de la sèrie (Ended)' },
  { key: 'awards', insertText: 'awards:', category: 'textField', en: 'Awards or nominations', ca: 'Premis o nominacions' },
  { key: 'title', insertText: 'title:', category: 'textField', en: 'Title text', ca: 'Text al títol' },
  { key: 'list', insertText: 'list:', category: 'textField', en: 'In watchlist (or -list: to exclude)', ca: 'A la llista (o -list: per excloure)' },
  { key: 'keyword', insertText: 'keyword:', category: 'textField', en: 'General keyword', ca: 'Paraula clau general' },
  { key: 'genre', insertText: 'genre:', category: 'textField', en: 'Specific genre', ca: 'Gènere concret' },
  { key: 'type', insertText: 'type:', category: 'textField', en: 'Specific format (Movie, TV Series)', ca: 'Format concret (Movie, TV Series)' },
  { key: 'no_sequels', insertText: 'no_sequels', category: 'flag', en: 'Exclude sequels', ca: 'Exclou seqüeles' },
  { key: 'subscriptions', insertText: 'subscriptions', category: 'flag', en: 'On your streaming subscriptions', ca: 'A les teves subscripcions' },
  { key: 'unseen', insertText: 'unseen', category: 'flag', guestHidden: true, en: 'Not watched yet', ca: 'Encara no vistes' },
  { key: 'seen', insertText: 'seen', category: 'flag', guestHidden: true, en: 'Already watched', ca: 'Ja vistes' },
  { key: 'started', insertText: 'started', category: 'flag', guestHidden: true, en: 'In progress series', ca: 'Sèries començades' },
  { key: 'rated', insertText: 'rated', category: 'flag', guestHidden: true, en: 'Titles you rated', ca: 'Títols valorats per tu' },
];

const DEFAULT_CERTIFICATIONS = ['Unrated', 'G', 'PG', 'PG-13', 'R', 'NC-17', 'TV-MA', 'TV-14', 'Other'];
const DEFAULT_SERIES_STATUSES = ['Ended', 'Returning Series', 'Canceled', 'In Production'];

function rankAndSlice(
  candidates: QueryAutocompleteSuggestion[],
  prefix: string,
  limit: number,
): QueryAutocompleteSuggestion[] {
  const lower = prefix.toLowerCase();
  if (!lower) {
    return candidates.slice(0, limit);
  }
  const exactPrefix: QueryAutocompleteSuggestion[] = [];
  const containsMatch: QueryAutocompleteSuggestion[] = [];
  for (const item of candidates) {
    const labelLower = item.label.toLowerCase();
    const insertLower = item.insertText.toLowerCase();
    const descLower = item.description.toLowerCase();
    if (labelLower.startsWith(lower) || insertLower.startsWith(lower)) {
      exactPrefix.push(item);
    } else if (
      labelLower.includes(lower) ||
      insertLower.includes(lower) ||
      descLower.includes(lower)
    ) {
      containsMatch.push(item);
    }
  }
  return [...exactPrefix, ...containsMatch].slice(0, limit);
}

function resolveWordBoundsAfterCursor(query: string, cursor: number): number {
  let end = cursor;
  while (end < query.length && /[a-zA-Z0-9_-]/.test(query[end])) {
    end++;
  }
  return end;
}

export function getQueryAutocompleteSuggestions({
  query,
  cursor,
  metadata,
  flavor,
  locale,
  isGuest = false,
  availableWatchlists = [],
  includeEmpty = false,
  limit = 8,
}: AutocompleteContext): QueryAutocompleteSuggestion[] {
  const safeCursor = Math.max(0, Math.min(cursor, query.length));
  const before = query.slice(0, safeCursor);

  const fieldValueMatch = before.match(/([a-zA-Z_-]+)\s*[:=]\s*("?)([a-zA-Z0-9_ -]*)$/);
  if (fieldValueMatch) {
    const [fullMatch, rawField, quoteChar, rawVal] = fieldValueMatch;
    const field = normalizeFieldKey(rawField.replace(/^-+/, ''));
    const valOffsetInMatch = fullMatch.length - rawVal.length - quoteChar.length;
    const replaceStart = safeCursor - (fullMatch.length - valOffsetInMatch);
    const replaceEnd =
      quoteChar && query[safeCursor] === quoteChar
        ? safeCursor + 1
        : resolveWordBoundsAfterCursor(query, safeCursor);
    const valLower = rawVal.trim().toLowerCase();

    if (field === 'genre') {
      const genres = metadata?.genres ?? Object.keys(CA_GENRES);
      const items: QueryAutocompleteSuggestion[] = genres.map((g) => ({
        id: `genre:${g}`,
        category: 'genre',
        label: g,
        description: locale === 'ca' ? (CA_GENRES[g] ?? g) : 'Genre',
        insertText: formatTerm(g),
        replaceStart,
        replaceEnd,
      }));
      return rankAndSlice(items, valLower, limit);
    }

    if (MEDIA_TYPE_FIELD_NAMES.has(field)) {
      const types = metadata?.mediaTypes ?? Object.keys(CA_MEDIA_TYPES);
      const items: QueryAutocompleteSuggestion[] = types.map((t) => ({
        id: `type:${t}`,
        category: 'mediaType',
        label: t,
        description: locale === 'ca' ? (CA_MEDIA_TYPES[t] ?? t) : 'Format',
        insertText: formatTerm(t),
        replaceStart,
        replaceEnd,
      }));
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'country' || field === 'countries' || field === 'origin' || field === 'origin_country') {
      const countries = metadata?.originCountries ?? ['US', 'GB', 'ES', 'FR', 'JP', 'KR', 'DE', 'IT'];
      const items: QueryAutocompleteSuggestion[] = countries.map((code) => {
        const name = formatCountryName(code, locale) ?? code;
        return {
          id: `country:${code}`,
          category: 'country',
          label: code,
          description: name,
          insertText: code,
          replaceStart,
          replaceEnd,
        };
      });
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'lang' || field === 'language' || field === 'original_language') {
      const langs = metadata?.originalLanguages ?? ['en', 'es', 'ca', 'fr', 'ja', 'ko', 'de', 'it'];
      const items: QueryAutocompleteSuggestion[] = langs.map((code) => {
        const name = formatLanguageName(code, locale) ?? code;
        return {
          id: `lang:${code}`,
          category: 'language',
          label: code,
          description: name,
          insertText: code,
          replaceStart,
          replaceEnd,
        };
      });
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'cert' || field === 'certification' || field === 'mpaa' || field === 'age') {
      const certs = metadata?.certifications?.length
        ? ['Unrated', ...metadata.certifications, 'Other']
        : DEFAULT_CERTIFICATIONS;
      const uniqueCerts = Array.from(new Set(certs));
      const items: QueryAutocompleteSuggestion[] = uniqueCerts.map((cert) => ({
        id: `cert:${cert}`,
        category: 'certification',
        label: cert,
        description: locale === 'ca' ? 'Classificació per edat' : 'Age rating',
        insertText: formatTerm(cert),
        replaceStart,
        replaceEnd,
      }));
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'status' || field === 'series_status') {
      const statuses = metadata?.seriesStatuses?.length
        ? metadata.seriesStatuses
        : DEFAULT_SERIES_STATUSES;
      const items: QueryAutocompleteSuggestion[] = statuses.map((st) => ({
        id: `status:${st}`,
        category: 'status',
        label: st,
        description: locale === 'ca' ? 'Estat de la sèrie' : 'Series status',
        insertText: formatTerm(st),
        replaceStart,
        replaceEnd,
      }));
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'tag' || field === 'tags' || field === 'topic' || field === 'theme') {
      const tags = metadata?.popularTags ?? [];
      const items: QueryAutocompleteSuggestion[] = tags.map((tagSlug) => ({
        id: `tag:${tagSlug}`,
        category: 'tag',
        label: tagSlug,
        description: locale === 'ca' ? 'Etiqueta comunitària' : 'Community tag',
        insertText: formatTerm(tagSlug),
        replaceStart,
        replaceEnd,
      }));
      return rankAndSlice(items, valLower, limit);
    }

    if (field === 'list' || field === 'watchlist' || field === 'in_list') {
      const items: QueryAutocompleteSuggestion[] = [];
      const seenLabels = new Set<string>();
      for (const wl of availableWatchlists) {
        const key = wl.name.trim().toLowerCase();
        if (!key || seenLabels.has(key)) continue;
        seenLabels.add(key);
        items.push({
          id: `list:${wl.id}`,
          category: 'list',
          label: wl.name,
          description: wl.official
            ? locale === 'ca'
              ? 'Llista oficial'
              : 'Official list'
            : wl.ownerName
              ? wl.ownerName
              : locale === 'ca'
                ? 'Llista'
                : 'Watchlist',
          insertText: formatTerm(wl.name),
          replaceStart,
          replaceEnd,
        });
      }
      if (!isGuest) {
        const virtualOptions: { slug: string; en: string; ca: string }[] = [
          { slug: 'watched', en: 'Watched (virtual list)', ca: 'Vistes (llista virtual)' },
          { slug: 'in-progress', en: 'In progress (virtual list)', ca: 'En curs (llista virtual)' },
          { slug: 'reviewed', en: 'Reviewed (virtual list)', ca: 'Ressenyades (llista virtual)' },
        ];
        for (const v of virtualOptions) {
          items.push({
            id: `list:virtual:${v.slug}`,
            category: 'list',
            label: v.slug,
            description: v[locale],
            insertText: v.slug,
            replaceStart,
            replaceEnd,
          });
        }
      }
      return rankAndSlice(items, valLower, limit);
    }

    return [];
  }

  const wordMatch = before.match(/(?:^|[\s(-])([a-zA-Z_][a-zA-Z0-9_-]*)$/);
  const wordPrefix = wordMatch ? wordMatch[1] : '';
  if (!wordPrefix && !includeEmpty) {
    return [];
  }
  if (safeCursor < query.length && /[a-zA-Z0-9_-]/.test(query[safeCursor])) {
    return [];
  }

  const replaceStart = safeCursor - wordPrefix.length;
  const replaceEnd = safeCursor;
  const suggestions: QueryAutocompleteSuggestion[] = [];

  for (const op of ['AND', 'OR', 'NOT'] as const) {
    const opLabel = formatOperatorLabel(op, flavor);
    suggestions.push({
      id: `op:${op}`,
      category: 'operator',
      label: opLabel,
      description:
        locale === 'ca'
          ? op === 'AND'
            ? 'S’han de complir totes dues condicions'
            : op === 'OR'
              ? 'N’hi ha prou amb una condició'
              : 'Exclou la condició següent'
          : op === 'AND'
            ? 'Both conditions must match'
            : op === 'OR'
              ? 'Either condition can match'
              : 'Exclude matching titles',
      insertText: `${opLabel} `,
      replaceStart,
      replaceEnd,
    });
  }

  for (const entry of FIELD_DICTIONARY) {
    if (isGuest && entry.guestHidden) continue;
    suggestions.push({
      id: `field:${entry.key}`,
      category: entry.category,
      label: entry.key,
      description: entry[locale],
      insertText: entry.insertText,
      replaceStart,
      replaceEnd,
    });
  }

  const genres = metadata?.genres ?? Object.keys(CA_GENRES);
  for (const g of genres) {
    suggestions.push({
      id: `bare-genre:${normalizeKey(g)}`,
      category: 'genre',
      label: g,
      description: locale === 'ca' ? `${CA_GENRES[g] ?? g} (gènere)` : 'Genre',
      insertText: formatTerm(g),
      replaceStart,
      replaceEnd,
    });
  }

  const types = metadata?.mediaTypes ?? Object.keys(CA_MEDIA_TYPES);
  for (const t of types) {
    suggestions.push({
      id: `bare-type:${normalizeKey(t)}`,
      category: 'mediaType',
      label: t,
      description: locale === 'ca' ? `${CA_MEDIA_TYPES[t] ?? t} (format)` : 'Format',
      insertText: formatTerm(t),
      replaceStart,
      replaceEnd,
    });
  }

  return rankAndSlice(suggestions, wordPrefix, limit);
}
