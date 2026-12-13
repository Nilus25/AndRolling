import type { TranslationKey } from '../i18n';
import type { SortBy, SortDirection } from '../types/api';

export interface WatchlistSortOption {
  value: SortBy;
  labelKey: TranslationKey;
  defaultDir: SortDirection;
  authOnly?: boolean;
}

export const WATCHLIST_SORT_OPTIONS: readonly WatchlistSortOption[] = [
  { value: 'ADDED_AT', labelKey: 'browser.sortAddedAtDesc', defaultDir: 'DESC' },
  { value: 'RATING', labelKey: 'browser.sortRatingDesc', defaultDir: 'DESC' },
  { value: 'APP_RATING', labelKey: 'browser.sortAppRatingDesc', defaultDir: 'DESC' },
  { value: 'MY_RATING', labelKey: 'browser.sortMyRatingDesc', defaultDir: 'DESC', authOnly: true },
  { value: 'WATCHED_AT', labelKey: 'browser.sortWatchedAtDesc', defaultDir: 'DESC', authOnly: true },
  { value: 'YEAR', labelKey: 'browser.sortYearDesc', defaultDir: 'DESC' },
  { value: 'RUNTIME', labelKey: 'browser.sortRuntimeAsc', defaultDir: 'ASC' },
  { value: 'VOTES', labelKey: 'browser.sortVotesDesc', defaultDir: 'DESC' },
  { value: 'TITLE', labelKey: 'browser.sortTitleAsc', defaultDir: 'ASC' },
  { value: 'UNSEEN', labelKey: 'browser.sortUnseenFirst', defaultDir: 'DESC', authOnly: true },
  { value: 'STARTED', labelKey: 'browser.sortStartedFirst', defaultDir: 'DESC', authOnly: true },
];
