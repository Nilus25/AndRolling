import { CA_GENRES, CA_MEDIA_TYPES } from '../../i18n/ca';
import type { Locale } from '../../i18n/types';
import type { FilterMetadata } from '../../types/api';
import { formatCountryName, formatLanguageName } from '../formatters';
import { parseQueryChips } from './chips';
import { normalizeKey, unquote } from './lexer';
import { PREFIX_FIELD_REGEX, normalizeFieldKey, type QueryChip } from './types';

const NUMBER_FORMATTERS: Record<Locale, Intl.NumberFormat> = {
  en: new Intl.NumberFormat('en-US'),
  ca: new Intl.NumberFormat('ca-ES'),
};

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

const CA_SERIES_STATUS: Record<string, string> = {
  ended: 'finalitzada',
  returningseries: 'en emissió',
  canceled: 'cancel·lada',
  inproduction: 'en producció',
  planned: 'planificada',
  pilot: 'pilot',
};

function withCatalanDe(noun: string): string {
  const trimmed = noun.trim();
  if (/^[aeiouàèéíòóúüh]/i.test(trimmed)) {
    return `d’${trimmed}`;
  }
  return `de ${trimmed}`;
}

function capitalizeFirst(text: string): string {
  if (!text) return text;
  const first = text[0];
  if (first === first.toUpperCase()) return text;
  return `${first.toUpperCase()}${text.slice(1)}`;
}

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

function stripTermPrefix(raw: string): string {
  return unquote(raw.replace(PREFIX_FIELD_REGEX, ''));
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

function formatNumericComparison(raw: string, locale: Locale): string {
  const match = raw.match(/^([a-zA-Z0-9_-]+)\s*(<=|>=|!=|<>|==|<|>|=)\s*(.+)$/);
  if (!match) return raw;
  const [, fieldRaw, op, val] = match;
  const field = normalizeFieldKey(fieldRaw);
  const num = Number(val);

  if (field === 'year' || field === 'release_year' || field === 'releaseyear') {
    if (locale === 'ca') {
      if (op === '>=') return `del ${val} o posterior`;
      if (op === '>') return `posterior al ${val}`;
      if (op === '<=') return `fins al ${val}`;
      if (op === '<') return `anterior al ${val}`;
      if (op === '!=' || op === '<>') return `no del ${val}`;
      return `del ${val}`;
    }
    if (op === '>=') return `from ${val} or later`;
    if (op === '>') return `after ${val}`;
    if (op === '<=') return `${val} or earlier`;
    if (op === '<') return `before ${val}`;
    if (op === '!=' || op === '<>') return `not from ${val}`;
    return `from ${val}`;
  }

  if (
    field === 'runtime' ||
    field === 'runtime_mins' ||
    field === 'runtimemins' ||
    field === 'duration' ||
    field === 'mins'
  ) {
    if (locale === 'ca') {
      if (op === '<=') return `de màxim ${val} min`;
      if (op === '<') return `de menys de ${val} min`;
      if (op === '>=') return `d’almenys ${val} min`;
      if (op === '>') return `de més de ${val} min`;
      if (op === '!=' || op === '<>') return `no de ${val} min`;
      return `de ${val} min`;
    }
    if (op === '<=') return `up to ${val} min`;
    if (op === '<') return `under ${val} min`;
    if (op === '>=') return `at least ${val} min`;
    if (op === '>') return `over ${val} min`;
    if (op === '!=' || op === '<>') return `not ${val} min`;
    return `${val} min`;
  }

  if (
    field === 'votes' ||
    field === 'num_votes' ||
    field === 'numvotes' ||
    field === 'imdb_votes' ||
    field === 'imdbvotes' ||
    field === 'tmdb_votes' ||
    field === 'tmdbvotes'
  ) {
    const formattedVotes = Number.isFinite(num) ? NUMBER_FORMATTERS[locale].format(num) : val;
    const isImdb = field.startsWith('imdb');
    const isTmdb = field.startsWith('tmdb');
    const unit =
      locale === 'ca'
        ? isImdb
          ? 'vots d’IMDb'
          : isTmdb
            ? 'vots de TMDB'
            : 'vots'
        : isImdb
          ? 'IMDb votes'
          : isTmdb
            ? 'TMDB votes'
            : 'votes';
    if (op === '>=') return `${formattedVotes}+ ${unit}`;
    if (op === '>') return locale === 'ca' ? `més de ${formattedVotes} ${unit}` : `over ${formattedVotes} ${unit}`;
    if (op === '<=') return locale === 'ca' ? `fins a ${formattedVotes} ${unit}` : `up to ${formattedVotes} ${unit}`;
    if (op === '<') return locale === 'ca' ? `menys de ${formattedVotes} ${unit}` : `under ${formattedVotes} ${unit}`;
    if (op === '!=' || op === '<>') return locale === 'ca' ? `sense ${formattedVotes} ${unit}` : `not ${formattedVotes} ${unit}`;
    return `${formattedVotes} ${unit}`;
  }

  if (field === 'seasons' || field === 'season' || field === 'episodes' || field === 'episode' || field === 'eps') {
    const isSeason = field.startsWith('season');
    const singular = num === 1;
    const unit =
      locale === 'ca'
        ? isSeason
          ? singular
            ? 'temporada'
            : 'temporades'
          : singular
            ? 'episodi'
            : 'episodis'
        : isSeason
          ? singular
            ? 'season'
            : 'seasons'
          : singular
            ? 'episode'
            : 'episodes';
    if (locale === 'ca') {
      if (op === '<=') return `fins a ${val} ${unit}`;
      if (op === '<') return `menys de ${val} ${unit}`;
      if (op === '>=') return `almenys ${val} ${unit}`;
      if (op === '>') return `més de ${val} ${unit}`;
      if (op === '!=' || op === '<>') return `no ${val} ${unit}`;
      return `${val} ${unit}`;
    }
    if (op === '<=') return `up to ${val} ${unit}`;
    if (op === '<') return `under ${val} ${unit}`;
    if (op === '>=') return `at least ${val} ${unit}`;
    if (op === '>') return `over ${val} ${unit}`;
    if (op === '!=' || op === '<>') return `not ${val} ${unit}`;
    return `${val} ${unit}`;
  }

  const labelMap: Record<string, { en: string; ca: string; suffix?: string }> = {
    rating: { en: 'rating', ca: 'nota' },
    imdb: { en: 'IMDb', ca: 'IMDb' },
    imdb_rating: { en: 'IMDb', ca: 'IMDb' },
    imdbrating: { en: 'IMDb', ca: 'IMDb' },
    tmdb: { en: 'TMDB', ca: 'TMDB' },
    tmdb_rating: { en: 'TMDB', ca: 'TMDB' },
    tmdbrating: { en: 'TMDB', ca: 'TMDB' },
    rt: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
    rt_score: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
    rotten: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
    rotten_tomatoes: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
    mc: { en: 'Metacritic', ca: 'Metacritic' },
    mc_score: { en: 'Metacritic', ca: 'Metacritic' },
    metacritic: { en: 'Metacritic', ca: 'Metacritic' },
    app: { en: 'And... Rolling!', ca: 'And... Rolling!' },
    app_rating: { en: 'And... Rolling!', ca: 'And... Rolling!' },
    apprating: { en: 'And... Rolling!', ca: 'And... Rolling!' },
    androlling: { en: 'And... Rolling!', ca: 'And... Rolling!' },
    popularity: { en: 'popularity', ca: 'popularitat' },
    pop: { en: 'popularity', ca: 'popularitat' },
  };

  const meta = labelMap[field];
  const label = meta ? meta[locale] : field;
  const suffix = meta?.suffix ?? '';

  if (op === '>=') return `${label} ${val}${suffix}+`;
  if (op === '>') return locale === 'ca' ? `${label} > ${val}${suffix}` : `${label} over ${val}${suffix}`;
  if (op === '<=') return locale === 'ca' ? `${label} màx. ${val}${suffix}` : `${label} up to ${val}${suffix}`;
  if (op === '<') return locale === 'ca' ? `${label} < ${val}${suffix}` : `${label} under ${val}${suffix}`;
  if (op === '!=' || op === '<>') {
    return locale === 'ca' ? `${label} diferent de ${val}${suffix}` : `${label} not ${val}${suffix}`;
  }
  return `${label} ${val}${suffix}`;
}

function formatTextLeaf(raw: string, locale: Locale): string {
  const colonIdx = raw.indexOf(':');
  if (colonIdx <= 0) {
    const val = unquote(raw);
    return locale === 'ca' ? `amb "${val}"` : `matching "${val}"`;
  }

  const field = normalizeFieldKey(raw.slice(0, colonIdx));
  const val = unquote(raw.slice(colonIdx + 1));

  if (locale === 'ca') {
    switch (field) {
      case 'director':
      case 'directors':
        return `dirigides per ${val}`;
      case 'actor':
      case 'actors':
      case 'star':
      case 'stars':
        return `amb ${val} al repartiment`;
      case 'writer':
      case 'writers':
        return `amb guió ${withCatalanDe(val)}`;
      case 'composer':
      case 'composers':
      case 'music':
        return `amb música ${withCatalanDe(val)}`;
      case 'dop':
      case 'cinematographer':
      case 'cinematography':
        return `amb fotografia ${withCatalanDe(val)}`;
      case 'creator':
      case 'creators':
      case 'showrunner':
        return `creades per ${val}`;
      case 'person':
      case 'people':
      case 'cast':
      case 'crew':
        return `amb ${val}`;
      case 'studio':
      case 'studios':
      case 'network':
      case 'networks':
      case 'company':
        return withCatalanDe(val);
      case 'provider':
      case 'providers':
      case 'streaming':
      case 'platform':
      case 'service':
        return `a ${val}`;
      case 'country':
      case 'countries':
      case 'origin':
      case 'origin_country': {
        const name = formatCountryName(val, 'ca');
        return withCatalanDe(name ?? val.toUpperCase());
      }
      case 'lang':
      case 'language':
      case 'original_language': {
        const name = formatLanguageName(val, 'ca');
        return `en ${(name ?? val).toLowerCase()}`;
      }
      case 'cert':
      case 'certification':
      case 'mpaa':
      case 'age':
        return `classificació ${val}`;
      case 'status':
      case 'series_status': {
        const mapped = CA_SERIES_STATUS[normalizeKey(val)] ?? val.toLowerCase();
        return `estat: ${mapped}`;
      }
      case 'tag':
      case 'tags':
      case 'topic':
      case 'theme':
        return `amb l’etiqueta "${val}"`;
      case 'awards':
      case 'award':
      case 'oscar':
      case 'oscars':
        return `amb premis ${val}`;
      case 'title':
        return `amb títol "${val}"`;
      default:
        return `amb "${val}"`;
    }
  }

  switch (field) {
    case 'director':
    case 'directors':
      return `directed by ${val}`;
    case 'actor':
    case 'actors':
    case 'star':
    case 'stars':
      return `starring ${val}`;
    case 'writer':
    case 'writers':
      return `written by ${val}`;
    case 'composer':
    case 'composers':
    case 'music':
      return `music by ${val}`;
    case 'dop':
    case 'cinematographer':
    case 'cinematography':
      return `cinematography by ${val}`;
    case 'creator':
    case 'creators':
    case 'showrunner':
      return `created by ${val}`;
    case 'person':
    case 'people':
    case 'cast':
    case 'crew':
      return `featuring ${val}`;
    case 'studio':
    case 'studios':
    case 'network':
    case 'networks':
    case 'company':
      return `from ${val}`;
    case 'provider':
    case 'providers':
    case 'streaming':
    case 'platform':
    case 'service':
      return `on ${val}`;
    case 'country':
    case 'countries':
    case 'origin':
    case 'origin_country': {
      const name = formatCountryName(val, 'en');
      return `from ${name ?? val.toUpperCase()}`;
    }
    case 'lang':
    case 'language':
    case 'original_language': {
      const name = formatLanguageName(val, 'en');
      return `in ${name ?? val}`;
    }
    case 'cert':
    case 'certification':
    case 'mpaa':
    case 'age':
      return `rated ${val}`;
    case 'status':
    case 'series_status':
      return `status: ${val}`;
    case 'tag':
    case 'tags':
    case 'topic':
    case 'theme':
      return `tagged "${val}"`;
    case 'awards':
    case 'award':
    case 'oscar':
    case 'oscars':
      return `with ${val} awards`;
    case 'title':
      return `titled "${val}"`;
    default:
      return `matching "${val}"`;
  }
}

function formatFlagLeaf(chip: QueryChip, locale: Locale, negatedOverride?: boolean): string {
  const baseNegated = isNegatedFlag(chip.raw);
  const negated = negatedOverride ? !baseNegated : baseNegated;

  if (chip.kind === 'seen') {
    if (locale === 'ca') return negated ? 'no vistes' : 'ja vistes';
    return negated ? 'unseen' : 'already watched';
  }
  if (chip.kind === 'started') {
    if (locale === 'ca') return negated ? 'no començades' : 'començades';
    return negated ? 'not started' : 'in progress';
  }
  if (chip.kind === 'rated') {
    if (locale === 'ca') return negated ? 'sense valorar' : 'valorades';
    return negated ? 'not rated' : 'rated by you';
  }
  if (chip.kind === 'sequel') {
    if (locale === 'ca') return negated ? 'sense seqüeles' : 'només seqüeles';
    return negated ? 'excluding sequels' : 'sequels only';
  }
  if (chip.kind === 'subscriptions') {
    if (locale === 'ca') {
      return negated ? 'fora de les teves subscripcions' : 'a les teves subscripcions';
    }
    return negated ? 'not on your subscriptions' : 'on your subscriptions';
  }
  return unquote(chip.raw);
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

function isBooleanFlagChip(chip: QueryChip): boolean {
  return (
    chip.kind === 'seen' ||
    chip.kind === 'started' ||
    chip.kind === 'rated' ||
    chip.kind === 'sequel' ||
    chip.kind === 'subscriptions'
  );
}

function renderLeaf(chip: QueryChip, locale: Locale): string {
  if (chip.kind === 'genre') {
    return formatGenreLabel(chip.raw, locale);
  }
  if (chip.kind === 'mediaType') {
    return formatMediaTypeLabel(chip.raw, locale);
  }
  if (chip.kind === 'comparison') {
    return formatNumericComparison(chip.raw, locale);
  }
  if (chip.kind === 'text') {
    return formatTextLeaf(chip.raw, locale);
  }
  if (isBooleanFlagChip(chip)) {
    return formatFlagLeaf(chip, locale);
  }
  return unquote(chip.raw);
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
