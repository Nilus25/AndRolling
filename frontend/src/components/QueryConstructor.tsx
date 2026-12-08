import { useMemo, useState } from 'react';
import { useI18n } from '../i18n';
import {
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  GripVertical,
  HelpCircle,
  Plus,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import type { FilterMetadata, QueryFlavor } from '../types/api';
import {
  appendClauseToQuery,
  chipsToPlainEnglishPreview,
  chipsToQuery,
  cleanAdjacentOperators,
  formatChipLabel,
  formatOperatorLabel,
  getFlavorDescriptor,
  parseQueryChips,
  validateQuerySyntax,
  type QueryChip,
} from '../utils/query';

interface QueryConstructorProps {
  query: string;
  metadata: FilterMetadata | null;
  flavor: QueryFlavor;
  isGuest?: boolean;
  onChange: (nextQuery: string) => void;
}

const COMPARATORS = ['>=', '>', '<=', '<', '==', '!='] as const;
const NUMERIC_FIELDS = [
  { value: 'rating', en: 'rating · Score', ca: 'rating · Puntuació', placeholder: '8.0', step: '0.1' },
  { value: 'imdb', en: 'imdb · IMDb (0-10)', ca: 'imdb · IMDb (0-10)', placeholder: '8.0', step: '0.1' },
  { value: 'tmdb', en: 'tmdb · TMDB (0-10)', ca: 'tmdb · TMDB (0-10)', placeholder: '7.5', step: '0.1' },
  { value: 'rt', en: 'rt · Rotten Tomatoes (%)', ca: 'rt · Rotten Tomatoes (%)', placeholder: '85', step: '1' },
  { value: 'mc', en: 'mc · Metacritic (%)', ca: 'mc · Metacritic (%)', placeholder: '75', step: '1' },
  { value: 'app_rating', en: 'app_rating · App rating', ca: 'app_rating · Puntuació app', placeholder: '8.0', step: '0.1' },
  { value: 'popularity', en: 'popularity · TMDB trend', ca: 'popularity · Popularitat TMDB', placeholder: '25', step: '1' },
  { value: 'year', en: 'year · Release year', ca: 'year · Any d’estrena', placeholder: '2000', step: '1' },
  { value: 'runtime', en: 'runtime · Duration (min)', ca: 'runtime · Durada (min)', placeholder: '110', step: '5' },
  { value: 'votes', en: 'votes · Vote count', ca: 'votes · Nombre de vots', placeholder: '50000', step: '1000' },
  { value: 'seasons', en: 'seasons · TV seasons', ca: 'seasons · Temporades', placeholder: '2', step: '1' },
  { value: 'episodes', en: 'episodes · TV episodes', ca: 'episodes · Episodis', placeholder: '12', step: '1' },
] as const;

const TEXT_FIELD_OPTIONS = [
  { value: 'director', en: 'director: · Director', ca: 'director: · Direcció' },
  { value: 'title', en: 'title: · Title', ca: 'title: · Títol' },
  { value: 'keyword', en: 'keyword: · Plot keyword', ca: 'keyword: · Paraula clau' },
  { value: 'person', en: 'person: · Cast or crew', ca: 'person: · Repartiment o equip' },
  { value: 'actor', en: 'actor: · Cast member', ca: 'actor: · Actor/actriu' },
  { value: 'writer', en: 'writer: · Screenwriter', ca: 'writer: · Guionista' },
  { value: 'composer', en: 'composer: · Composer', ca: 'composer: · Compositor/a' },
  { value: 'dop', en: 'dop: · Cinematographer', ca: 'dop: · Fotografia' },
  { value: 'creator', en: 'creator: · Series creator', ca: 'creator: · Creador/a' },
  { value: 'studio', en: 'studio: · Production studio', ca: 'studio: · Estudi' },
  { value: 'tag', en: 'tag: · Custom tag', ca: 'tag: · Etiqueta' },
  { value: 'provider', en: 'provider: · Streaming service', ca: 'provider: · Plataforma' },
  { value: 'country', en: 'country: · Country (ES, US)', ca: 'country: · País (ES, US)' },
  { value: 'lang', en: 'lang: · Language (en, ja)', ca: 'lang: · Idioma (en, ja)' },
  { value: 'cert', en: 'cert: · Age rating (PG-13, R)', ca: 'cert: · Classificació (PG-13, R)' },
  { value: 'status', en: 'status: · Series status (Ended)', ca: 'status: · Estat sèrie (Ended)' },
  { value: 'awards', en: 'awards: · Awards & noms', ca: 'awards: · Premis i nominacions' },
] as const;

type TextFieldOption = (typeof TEXT_FIELD_OPTIONS)[number]['value'];

const LOGIC_TOOLTIPS: Record<'en' | 'ca', Record<string, string>> = {
  en: {
    AND: 'Insert AND: both conditions must match',
    OR: 'Insert OR: either condition can match',
    '(': 'Insert (: open a grouped sub-expression',
    ')': 'Insert ): close a grouped sub-expression',
    NOT: 'Insert NOT: exclude titles matching the next condition',
    no_sequels: 'Exclude sequels and follow-up installments',
    subscriptions: 'Only titles available on your streaming subscriptions',
    unseen: 'Only titles you have not watched yet',
    seen: 'Only titles you have already watched',
    started: 'Only series or titles you have started watching',
    rated: 'Only titles you have rated',
  },
  ca: {
    AND: 'Insereix AND: s’han de complir totes dues condicions',
    OR: 'Insereix OR: n’hi ha prou amb una de les condicions',
    '(': 'Insereix (: obre un grup de condicions',
    ')': 'Insereix ): tanca un grup de condicions',
    NOT: 'Insereix NOT: exclou títols que compleixin la condició següent',
    no_sequels: 'Exclou seqüeles i continuacions',
    subscriptions: 'Només títols disponibles a les teves subscripcions',
    unseen: 'Només títols que encara no has vist',
    seen: 'Només títols que ja has vist',
    started: 'Només sèries o títols que ja has començat',
    rated: 'Només títols que has valorat',
  },
};

function chipClassName(chip: QueryChip): string {
  switch (chip.kind) {
    case 'operator':
    case 'paren':
      return 'border-[#00E5FF]/60 bg-[#00E5FF]/15 text-[#00E5FF]';
    case 'not':
      return 'border-[#FF2E54]/70 bg-[#FF2E54]/20 text-[#FF6B8A]';
    case 'seen':
      return 'border-[#39FF14]/60 bg-[#39FF14]/15 text-[#39FF14]';
    case 'started':
      return 'border-[#9B6BFF]/70 bg-[#9B6BFF]/20 text-[#C8B2FF]';
    case 'rated':
      return 'border-[#D946EF]/70 bg-[#D946EF]/20 text-[#F5D0FE]';
    case 'sequel':
      return 'border-[#39FF14]/60 bg-[#39FF14]/15 text-[#39FF14]';
    case 'subscriptions':
      return 'border-[#00E5FF]/60 bg-[#00E5FF]/15 text-[#00E5FF]';
    case 'comparison': {
      const lower = chip.raw.toLowerCase();
      if (lower.startsWith('rating')) {
        return 'border-[#FFE600]/65 bg-[#FFE600]/15 text-[#FFE600]';
      }
      if (lower.startsWith('runtime') || lower.startsWith('duration') || lower.startsWith('mins')) {
        return 'border-[#00E5FF]/65 bg-[#00E5FF]/15 text-[#00E5FF]';
      }
      return 'border-cyan-300/40 bg-[#0D213F] text-cyan-100';
    }
    case 'genre':
    case 'mediaType':
    case 'text':
      return 'border-cyan-300/40 bg-[#0D213F] text-cyan-50';
    default:
      return 'border-[#FF2E54]/60 bg-[#FF2E54]/15 text-rose-200';
  }
}

export function QueryConstructor({
  query,
  metadata,
  flavor,
  isGuest = false,
  onChange,
}: QueryConstructorProps) {
  const { t, locale } = useI18n();
  const [open, setOpen] = useState(false);
  const [guideOpen, setGuideOpen] = useState(false);
  const [dragIndex, setDragIndex] = useState<number | null>(null);
  const [dragOverIndex, setDragOverIndex] = useState<number | null>(null);

  const [numField, setNumField] = useState<(typeof NUMERIC_FIELDS)[number]['value']>('rating');
  const [numOp, setNumOp] = useState<(typeof COMPARATORS)[number]>('>=');
  const [numVal, setNumVal] = useState('');

  const [textField, setTextField] = useState<TextFieldOption>('director');
  const [textVal, setTextVal] = useState('');

  const validation = useMemo(() => validateQuerySyntax(query, metadata), [query, metadata]);
  const chips = useMemo(() => parseQueryChips(query, metadata), [query, metadata]);
  const flavorDesc = getFlavorDescriptor(flavor);
  const englishPreview = useMemo(
    () => (validation.valid ? chipsToPlainEnglishPreview(chips, locale) : ''),
    [chips, locale, validation.valid],
  );
  const tooltips = LOGIC_TOOLTIPS[locale];

  const insertToken = (rawToken: string) => {
    const current = query.trim();
    if (!current) {
      onChange(rawToken);
      return;
    }
    if (rawToken === ')') {
      onChange(`${current})`);
      return;
    }
    if (current.endsWith('(')) {
      onChange(`${current}${rawToken}`);
      return;
    }
    onChange(`${current} ${rawToken}`);
  };

  const handleAddNumericRule = () => {
    const cleaned = numVal.trim();
    if (!cleaned || Number.isNaN(Number(cleaned)) || Number(cleaned) < 0) return;
    const clause = `${numField} ${numOp} ${cleaned}`;
    onChange(appendClauseToQuery(query, clause, 'AND', metadata));
    setNumVal('');
  };

  const handleAddTextRule = () => {
    const cleaned = textVal.trim().replace(/"/g, '');
    if (!cleaned) return;
    const clause = `${textField}:"${cleaned}"`;
    onChange(appendClauseToQuery(query, clause, 'AND', metadata));
    setTextVal('');
  };

  const handleRemoveChip = (index: number) => {
    const remaining = chips.filter((_, idx) => idx !== index);
    onChange(chipsToQuery(cleanAdjacentOperators(remaining)));
  };

  const moveChip = (fromIndex: number, toIndex: number) => {
    if (toIndex < 0 || toIndex >= chips.length || fromIndex === toIndex) return;
    const reordered = [...chips];
    const [moved] = reordered.splice(fromIndex, 1);
    reordered.splice(toIndex, 0, moved);
    onChange(chipsToQuery(reordered));
  };

  const handleDrop = (targetIndex: number) => {
    if (dragIndex !== null && dragIndex !== targetIndex) {
      moveChip(dragIndex, targetIndex);
    }
    setDragIndex(null);
    setDragOverIndex(null);
  };

  const selectedNumMeta = NUMERIC_FIELDS.find((f) => f.value === numField) ?? NUMERIC_FIELDS[0];

  return (
    <div className="space-y-3 rounded border-2 border-[#00E5FF]/45 bg-[#061326] p-3 shadow-[0_0_16px_rgba(0,229,255,0.1)]">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <button
          type="button"
          aria-expanded={open}
          onClick={() => setOpen((v) => !v)}
          className="flex flex-1 flex-wrap items-center gap-2 text-left"
        >
          <Sparkles className="h-3.5 w-3.5 shrink-0 text-[#00E5FF]" aria-hidden="true" />
          <span className="font-display text-xs font-extrabold tracking-wide text-[#00E5FF]">
            {t('query.title')}
          </span>
          <span className="rounded border border-[#00E5FF]/35 bg-[#091B33] px-1.5 py-0.5 text-[10px] font-bold text-cyan-200/85">
            {flavorDesc.name}
          </span>
          {query.trim() &&
            (validation.valid ? (
              <span className="inline-flex items-center gap-1 rounded bg-[#39FF14]/15 px-1.5 py-0.5 text-[10px] font-extrabold text-[#39FF14]">
                <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                {t('query.active')}
              </span>
            ) : (
              <span className="inline-flex items-center gap-1 rounded bg-[#FF2E54]/20 px-1.5 py-0.5 text-[10px] font-extrabold text-[#FF6B8A]">
                <AlertTriangle className="h-3 w-3" aria-hidden="true" />
                {t('query.syntax')}
              </span>
            ))}
        </button>

        <div className="flex items-center gap-1.5">
          {open && (
            <>
              <button
                type="button"
                aria-pressed={guideOpen}
                onClick={() => setGuideOpen((v) => !v)}
                className={`inline-flex items-center gap-1 rounded border px-2 py-0.5 text-[11px] font-bold transition ${
                  guideOpen
                    ? 'border-[#00E5FF] bg-[#00E5FF] text-[#061326]'
                    : 'border-[#00E5FF]/40 bg-[#091B33] text-cyan-200 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                }`}
              >
                <HelpCircle className="h-3 w-3" aria-hidden="true" />
                <span>{t('query.syntaxGuide')}</span>
              </button>

              {query.trim() && (
                <button
                  type="button"
                  onClick={() => onChange('')}
                  className="inline-flex items-center gap-1 rounded border border-[#FF2E54]/50 bg-[#091B33] px-2 py-0.5 text-[11px] font-bold text-[#FF6B8A] hover:border-[#FF2E54] hover:bg-[#FF2E54]/15"
                >
                  <Trash2 className="h-3 w-3" aria-hidden="true" />
                  <span>{t('query.clear')}</span>
                </button>
              )}
            </>
          )}

          <button
            type="button"
            aria-expanded={open}
            aria-label={open ? 'Collapse' : 'Expand'}
            onClick={() => setOpen((v) => !v)}
            className="text-cyan-300/80 hover:text-[#00E5FF]"
          >
            {open ? (
              <ChevronUp className="h-4 w-4" aria-hidden="true" />
            ) : (
              <ChevronDown className="h-4 w-4" aria-hidden="true" />
            )}
          </button>
        </div>
      </div>

      {!open && englishPreview && (
        <p className="rounded border border-[#00E5FF]/20 bg-[#091B33]/80 px-2.5 py-1.5 text-[11px] italic text-cyan-100/85">
          {englishPreview}
        </p>
      )}

      {!open && !validation.valid && validation.error && (
        <p role="alert" className="font-mono text-[11px] font-bold text-[#FF6B8A]">
          {validation.error}
        </p>
      )}

      {open && (
        <>
          {guideOpen && (
            <div className="space-y-2 rounded border border-[#00E5FF]/45 bg-[#091B33] p-3 text-xs text-cyan-100/90">
              <div className="flex items-center justify-between gap-2">
                <p className="font-display text-xs font-extrabold text-[#00E5FF]">
                  {t('query.syntaxGuideTitle')}
                </p>
                <button
                  type="button"
                  onClick={() => setGuideOpen(false)}
                  aria-label={t('query.syntaxGuideClose')}
                  className="text-cyan-300/70 hover:text-[#00E5FF]"
                >
                  <X className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              </div>
              <p className="text-[11px] leading-relaxed text-cyan-100/80">
                {t('query.syntaxGuideIntro')}
              </p>
              <div className="grid grid-cols-1 gap-1.5 font-mono text-[10px] sm:grid-cols-2">
                <div className="rounded bg-[#061326] p-1.5">
                  <span className="text-[#00E5FF]">imdb &gt;= 8</span> · <span className="text-[#00E5FF]">rt &gt;= 90</span> · <span className="text-[#00E5FF]">mc &gt;= 75</span> · <span className="text-[#00E5FF]">seasons &lt;= 3</span>
                </div>
                <div className="rounded bg-[#061326] p-1.5">
                  <span className="text-[#39FF14]">person:Kubrick</span> · <span className="text-[#39FF14]">studio:A24</span> · <span className="text-[#39FF14]">tag:noir</span>
                </div>
                <div className="rounded bg-[#061326] p-1.5">
                  <span className="text-[#FFE600]">cert:Unrated</span> · <span className="text-[#FFE600]">country:ES</span> · <span className="text-[#FFE600]">lang:ja</span> · <span className="text-[#FFE600]">status:Ended</span>
                </div>
                <div className="rounded bg-[#061326] p-1.5">
                  <span className="text-[#FF8DC7]">no_sequels</span> · <span className="text-[#00E5FF]">subscriptions</span> · <span className="text-[#9B6BFF]">started</span> · <span className="text-[#F5D0FE]">rated</span>
                </div>
              </div>
              <div className="flex justify-end">
                <a
                  href={locale === 'ca' ? '/ca/help.html#filters' : '/help.html#filters'}
                  target="_blank"
                  rel="noreferrer"
                  className="text-[11px] font-bold text-[#00E5FF] underline hover:text-cyan-200"
                >
                  {t('query.syntaxGuideFullLink')}
                </a>
              </div>
            </div>
          )}

          <div className="flex flex-wrap items-center gap-1.5">
            <span className="text-[10px] font-bold uppercase tracking-wider text-cyan-200/65">
              Logic:
            </span>
            {(['AND', 'OR', '(', ')'] as const).map((op) => (
              <button
                key={op}
                type="button"
                onClick={() => insertToken(op)}
                title={tooltips[op]}
                className="rounded border border-[#00E5FF]/55 bg-[#00E5FF]/10 px-2 py-0.5 font-mono text-[11px] font-extrabold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326]"
              >
                {op === 'AND' || op === 'OR' ? formatOperatorLabel(op, flavor) : op}
              </button>
            ))}
            <button
              type="button"
              onClick={() => insertToken('NOT')}
              title={tooltips.NOT}
              className="rounded border border-[#FF2E54]/65 bg-[#FF2E54]/15 px-2 py-0.5 font-mono text-[11px] font-extrabold text-[#FF6B8A] transition hover:bg-[#FF2E54] hover:text-white"
            >
              {formatOperatorLabel('NOT', flavor)}
            </button>
            <button
              type="button"
              onClick={() => onChange(appendClauseToQuery(query, 'no_sequels', 'AND', metadata))}
              title={tooltips.no_sequels}
              className="rounded border border-[#39FF14]/45 bg-[#39FF14]/10 px-2 py-0.5 font-mono text-[11px] font-bold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#061326]"
            >
              no_sequels
            </button>
            <button
              type="button"
              onClick={() => onChange(appendClauseToQuery(query, 'subscriptions', 'AND', metadata))}
              title={tooltips.subscriptions}
              className="rounded border border-[#00E5FF]/45 bg-[#00E5FF]/10 px-2 py-0.5 font-mono text-[11px] font-bold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326]"
            >
              subscriptions
            </button>
            {!isGuest && (
              <>
                <button
                  type="button"
                  onClick={() => onChange(appendClauseToQuery(query, 'unseen', 'AND', metadata))}
                  title={tooltips.unseen}
                  className="rounded border border-[#39FF14]/55 bg-[#39FF14]/10 px-2 py-0.5 font-mono text-[11px] font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#061326]"
                >
                  unseen
                </button>
                <button
                  type="button"
                  onClick={() => onChange(appendClauseToQuery(query, 'seen', 'AND', metadata))}
                  title={tooltips.seen}
                  className="rounded border border-[#39FF14]/35 bg-[#39FF14]/10 px-2 py-0.5 font-mono text-[11px] font-bold text-[#39FF14]/85 transition hover:bg-[#39FF14] hover:text-[#061326]"
                >
                  seen
                </button>
                <button
                  type="button"
                  onClick={() => onChange(appendClauseToQuery(query, 'started', 'AND', metadata))}
                  title={tooltips.started}
                  className="rounded border border-[#9B6BFF]/60 bg-[#9B6BFF]/15 px-2 py-0.5 font-mono text-[11px] font-bold text-[#C8B2FF] transition hover:bg-[#9B6BFF] hover:text-[#061326]"
                >
                  started
                </button>
                <button
                  type="button"
                  onClick={() => onChange(appendClauseToQuery(query, 'rated', 'AND', metadata))}
                  title={tooltips.rated}
                  className="rounded border border-[#D946EF]/60 bg-[#D946EF]/15 px-2 py-0.5 font-mono text-[11px] font-bold text-[#F5D0FE] transition hover:bg-[#D946EF] hover:text-[#061326]"
                >
                  rated
                </button>
              </>
            )}
          </div>

          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            <div className="flex items-center gap-1 rounded border border-[#00E5FF]/35 bg-[#091B33] p-1">
              <select
                aria-label="Numeric field"
                value={numField}
                onChange={(e) =>
                  setNumField(e.target.value as (typeof NUMERIC_FIELDS)[number]['value'])
                }
                className="rounded bg-[#061326] px-1.5 py-1 font-mono text-[11px] font-bold text-cyan-100 focus:outline-none"
              >
                {NUMERIC_FIELDS.map((f) => (
                  <option key={f.value} value={f.value}>
                    {f[locale]}
                  </option>
                ))}
              </select>
              <select
                aria-label="Comparator"
                value={numOp}
                onChange={(e) => setNumOp(e.target.value as (typeof COMPARATORS)[number])}
                className="rounded bg-[#061326] px-1.5 py-1 font-mono text-[11px] font-extrabold text-[#00E5FF] focus:outline-none"
              >
                {COMPARATORS.map((op) => (
                  <option key={op} value={op}>
                    {op}
                  </option>
                ))}
              </select>
              <input
                type="number"
                aria-label="Numeric comparison value"
                min="0"
                step={selectedNumMeta.step}
                placeholder={selectedNumMeta.placeholder}
                value={numVal}
                onChange={(e) => setNumVal(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    handleAddNumericRule();
                  }
                }}
                className="w-full min-w-0 rounded bg-[#061326] px-2 py-1 font-mono text-[11px] font-bold text-cyan-100 placeholder-cyan-200/35 focus:outline-none"
              />
              <button
                type="button"
                onClick={handleAddNumericRule}
                title="Add numeric comparison"
                aria-label="Add numeric comparison"
                className="inline-flex shrink-0 items-center justify-center rounded bg-[#00E5FF] px-2 py-1 text-[#061326] transition hover:bg-cyan-300"
              >
                <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>

            <div className="flex items-center gap-1 rounded border border-[#00E5FF]/35 bg-[#091B33] p-1">
              <select
                aria-label="Text field"
                value={textField}
                onChange={(e) => setTextField(e.target.value as TextFieldOption)}
                className="rounded bg-[#061326] px-1.5 py-1 font-mono text-[11px] font-bold text-cyan-100 focus:outline-none"
              >
                {TEXT_FIELD_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt[locale]}
                  </option>
                ))}
              </select>
              <input
                type="text"
                aria-label="Text rule value"
                placeholder="e.g. Nolan"
                value={textVal}
                onChange={(e) => setTextVal(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    handleAddTextRule();
                  }
                }}
                className="w-full min-w-0 rounded bg-[#061326] px-2 py-1 font-mono text-[11px] font-bold text-cyan-100 placeholder-cyan-200/35 focus:outline-none"
              />
              <button
                type="button"
                onClick={handleAddTextRule}
                title="Add text rule"
                aria-label="Add text rule"
                className="inline-flex shrink-0 items-center justify-center rounded bg-[#00E5FF] px-2 py-1 text-[#061326] transition hover:bg-cyan-300"
              >
                <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>
          </div>

          <input
            type="text"
            aria-label="Raw boolean filter query"
            value={query}
            onChange={(e) => onChange(e.target.value)}
            placeholder='e.g. (Movie AND (Horror AND Drama) AND NOT Romance) OR "TV Series"'
            className={`w-full rounded border-2 bg-[#091B33] px-3 py-2 font-mono text-xs font-bold focus:outline-none ${
              validation.valid
                ? 'border-[#00E5FF]/55 text-cyan-100 focus:border-[#00E5FF]'
                : 'border-[#FF2E54] text-[#FF6B8A] focus:border-[#FF2E54]'
            }`}
          />

          <div
            className={`min-h-[46px] rounded border-2 bg-[#091B33] p-2 transition ${
              validation.valid ? 'border-[#00E5FF]/30' : 'border-[#FF2E54]/80'
            }`}
          >
            {chips.length === 0 ? (
              <p className="py-1 text-center font-mono text-[11px] text-cyan-200/45">
                {t('query.emptyChips', { orLabel: flavorDesc.orLabel })}
              </p>
            ) : (
                <div className="flex flex-wrap items-center gap-1.5">
                  {chips.map((chip, idx) => (
                    <div
                      key={`${chip.id}-${idx}`}
                      draggable
                      tabIndex={0}
                      aria-label={`${formatChipLabel(chip, flavor)} token, use Left or Right arrow keys to reorder`}
                      onKeyDown={(e) => {
                        if (e.key === 'ArrowLeft') {
                          e.preventDefault();
                          moveChip(idx, idx - 1);
                        } else if (e.key === 'ArrowRight') {
                          e.preventDefault();
                          moveChip(idx, idx + 1);
                        }
                      }}
                      onDragStart={() => setDragIndex(idx)}
                      onDragOver={(e) => {
                        e.preventDefault();
                        setDragOverIndex(idx);
                      }}
                      onDragLeave={() => setDragOverIndex(null)}
                      onDrop={() => handleDrop(idx)}
                      onDragEnd={() => {
                        setDragIndex(null);
                        setDragOverIndex(null);
                      }}
                      className={`inline-flex cursor-grab items-center gap-1 rounded border px-2 py-0.5 font-mono text-xs font-extrabold transition focus:outline-none focus:ring-2 focus:ring-[#00E5FF] active:cursor-grabbing ${chipClassName(chip)} ${
                        dragOverIndex === idx ? 'scale-105 ring-2 ring-[#00E5FF]' : ''
                      }`}
                    >
                      <GripVertical className="h-3 w-3 opacity-50" aria-hidden="true" />
                      <span>{formatChipLabel(chip, flavor)}</span>
                      <button
                        type="button"
                        aria-label={`Remove ${chip.raw}`}
                        onClick={() => handleRemoveChip(idx)}
                        className="ml-0.5 rounded hover:bg-white/20"
                      >
                        <X className="h-3 w-3" aria-hidden="true" />
                      </button>
                    </div>
                  ))}
              </div>
            )}
          </div>

          {englishPreview && (
            <p className="rounded border border-[#00E5FF]/20 bg-[#091B33]/80 px-2.5 py-1.5 text-[11px] italic text-cyan-100/85">
              {englishPreview}
            </p>
          )}

          {!validation.valid && validation.error && (
            <p role="alert" className="font-mono text-[11px] font-bold text-[#FF6B8A]">
              {validation.error}
            </p>
          )}
        </>
      )}
    </div>
  );
}
