import type {
  CrewMemberResponse,
  FilterState,
  ReviewResponse,
  StreamingOfferResponse,
  StudioResponse,
  TitleTagResponse,
  UserSubscription,
  VirtualWatchlistResponse,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
} from '../types/api';

export const DEFAULT_PAGE_SIZE = 100;
export const SEARCH_DEBOUNCE_MS = 250;
export const FILTER_DEBOUNCE_MS = 250;
export const SPIN_HISTORY_LIMIT = 5;
export const CLIPBOARD_RESET_MS = 1800;
export const MIN_RELEASE_YEAR = 1888;
export const MIN_PASSWORD_LENGTH = 8;
export const VIRTUAL_ROW_ESTIMATE_PX = 74;
export const VIRTUAL_OVERSCAN = 5;
export const PREFETCH_THRESHOLD = 40;
export const SPIN_TRANSITION_MS = 1650;
export const SPIN_COMPLETE_MS = 1750;

export const STORAGE_FILTER_PREFIX = 'cr_filter_';
export const STORAGE_WATCHLIST_PREFIX = 'cr_watchlist_';
export const STORAGE_WATCH_REGION_KEY = 'cr_watch_region';
export const STORAGE_SUBSCRIPTIONS_KEY = 'cr_subscriptions';

export const EMPTY_FILTER: FilterState = {
  minRating: '',
  maxRating: '',
  minYear: '',
  maxYear: '',
  minRuntime: '',
  maxRuntime: '',
  minVotes: '',
  maxVotes: '',
  genres: [],
  mediaTypes: [],
  keywords: '',
  excludeSeen: false,
  startedOnly: false,
  query: '',
  originCountries: [],
  certifications: [],
  originalLanguages: [],
  minSeasons: '',
  maxSeasons: '',
  seriesStatuses: [],
  excludeSequels: true,
  onlyOnMySubscriptions: false,
  includeLists: [],
  excludeLists: [],
};

export const EMPTY_STRING_ARRAY: string[] = [];
export const EMPTY_WATCHLISTS: WatchlistResponse[] = [];
export const EMPTY_VIRTUAL_LISTS: VirtualWatchlistResponse[] = [];
export const EMPTY_SUBSCRIPTIONS: UserSubscription[] = [];
export const EMPTY_TAGS: WatchlistTagResponse[] = [];
export const EMPTY_TAG_LINKS: WatchlistTagLinkResponse[] = [];
export const EMPTY_OFFERS: StreamingOfferResponse[] = [];
export const EMPTY_STUDIOS: StudioResponse[] = [];
export const EMPTY_CREW: CrewMemberResponse[] = [];
export const EMPTY_REVIEWS: ReviewResponse[] = [];
export const EMPTY_TITLE_TAGS: TitleTagResponse[] = [];
