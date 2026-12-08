---
name: frontend-performance
description: Performance, GPU compositing, bounded cache, abortable prefetch, virtualization, and React render-hygiene rules for the And... Rolling! frontend (frontend/). Load before designing or implementing interactive views, modals, lists, animations, hooks, or client caches.
---

# Frontend Performance & Memory Hygiene

Apply these practices on every new or modified `frontend/` feature to prevent UI input lag, compositor stalls, and memory growth.

## 1. CSS & GPU Compositing Budget
- **Zero Heavy Paint Filters in Overlays**: Never render full-viewport SVG `<feGaussianBlur>`, animated `<feTurbulence>` noise (`background-position` repaints), or infinite non-composited animations (`box-shadow`, `background-position`, `filter`, `width`/`height`). Use pure-CSS gradients and animate only `transform` and `opacity`.
- **No Stacked Modal Blurs**: Modals must not stack `backdrop-blur-*` layers over active backdrops or lists. Use solid/translucent dark overlays (`bg-[#04010C]/85`).
- **Pause Ambient Loops Under Modals**: Acquire `acquireModalBackdropLock()` (via `Modal` / `body[data-modal-open="true"]`) so background decorative loops (`gold-shimmer`, etc.) pause automatically while any modal is open.
- **Default Heavy Visuals OFF**: Purely decorative shaders or lighting cones default to `false`, persist via `displayPreferences.ts`, and only mount their DOM nodes when enabled.

## 2. Bounded Caches & Session Cleanliness
- **Always Bound Module Caches**: Every client cache (`detailsCache`, `browseCache`) must enforce an explicit entry cap with LRU eviction (`delete` before `set`) and/or a TTL (e.g., 60 entries / 10m TTL for media details, 12 entries for catalog browse). Never let caches grow unbounded across a session.
- **Purge on Auth & Session Boundaries**: Clear cached user/session data and optimistic UI override maps (`clearMediaDetailsCache()`, `clearCatalogBrowseCache()`, `setCatalogWatchlistOverrides({})`) on login, logout, guest switch, and 401 session expiration.

## 3. Abortable Requests, Prefetching & Image Budgets
- **Debounce & Bound Prefetches**: Debounce rapid traversal prefetches (e.g., `150ms`), limit prefetch scope to `±1` adjacent neighbor (never `±3`), and pass `AbortSignal` into API helpers with ref-counted inflight waiter tracking so skipped items abort cleanly.
- **Tight Image Preloads**: Preload only immediately essential image resolutions (`w342` poster + `w780` backdrop). Defer off-screen cast/provider imagery with `loading="lazy"` and `decoding="async"`.

## 4. React Render Stability & Scroll Performance
- **Preserve `React.memo` Effectiveness**: Wrap expensive rows, cards, and panels in `React.memo`. Never pass freshly allocated `?? []`, `new Set()`, or inline lambdas from parent render loops—memoize derived values (`useMemo` / `useCallback`) and reuse module-level empty constants (`EMPTY_*`).
- **Keep Observers & Global Listeners Stable**: Pass minimal lifecycle dependencies (e.g., `[open]`) to `ResizeObserver` and global `keydown` effects, reading mutable callbacks/state through refs so navigating between items does not tear down observers every step.
- **Throttle Scroll Listeners with `rAF`**: Batch scroll-position and infinite-scroll checks inside `requestAnimationFrame` (`rAF`) and cancel any pending frame ID on unmount.
- **Cache `Intl` Formatters**: Instantiate `Intl.DisplayNames`, `Intl.NumberFormat`, and `Intl.DateTimeFormat` once at module scope (or memoized cache map), never inside render loops.

## 5. List Virtualization & Verification
- **Virtualize Long Grids & Lists**: Use `@tanstack/react-virtual` (`overscan: 3`) for potentially large collections (`WatchlistBrowser`, `CatalogSearchModal`). Provide a non-zero fallback rect in `observeElementRect` (e.g., `{ width: 960, height: 640 }`) so Vitest jsdom renders virtual items accurately.
- **Verification**: Run `npm run lint`, `npm run build`, and `npm test` in `frontend/` after performance or UI refactors.
