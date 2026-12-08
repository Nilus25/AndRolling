---
name: androlling-ui
description: UI color theory, visual motifs, button styling, spatial UX ergonomics, layout preservation, and copywriting conventions for the And... Rolling! frontend (frontend/). Load before any frontend UI, CSS, or copy change.
---

# And... Rolling! UI & Copywriting Rules

Follow these conventions whenever modifying `frontend/` components, styles, or user-facing copy:

## 1. Semantic Color Meaning (Consistent Everywhere)
- **Yellow / Gold (`#FFE600`) = IMDb & Winner**: Ratings (`★`, Min/Max Rating, Cinematheque Avg Rating), **all IMDb links & hover highlights** (Watchlist browser cell/title hover, Recently Screened hover, Last-Session link hover, `Open IMDb`), Golden 35mm Rolling Strip, and Golden Ticket winner shimmer.
- **Cyan / Blue (`#00E5FF`) = Runtime & Technical/Utility**: Runtime (`1h 42m`, Min/Max Runtime), **Query Constructor** (`#061326` + `#00E5FF`, collapsible & closed by default), and **Settings** modal (calm `#0D0620` dark purple + `#00E5FF` — understated vs. main neon panels).
- **Neon Green (`#39FF14`) = Seen, Progress & Primary Action**: Seen state, progress bar, `Unseen Only`, primary `Spin the reel!` CTA, and `AndRolling` `Tilt Neon` glass-tube title (`#EEFFE8` core + `#39FF14` glow).
- **Violet (`#9B6BFF`) = In Progress (`Started`)**: Mid-watch episodic state (`TV Series`, `TV Mini Series`) on Watchlist browser cells and PickCard, distinct from `#39FF14` Seen and complementary to `#FFE600` Gold and `#FF7A00` Orange.
- **Red (`#FF2E54`) = Destructive / Negation / Errors**: Delete, Reset Filters, `NOT`, close/logout hover, and error banners.
- **Neutral (`white` / `purple-200`)**: Movie titles, year, vote counts, and non-highlighted secondary chrome.

## 2. Button & Interaction Styling Rules
- **Panel-Matched Default**: Neutral action buttons inherit their host panel's color family (`border-[panel]/50–60`, dark `#090118`/`#14062B`/`#1A0801` surface) instead of borrowing unrelated neon colors.
- **Mark / Mark as Seen Pattern**: Unseen state uses `<Eye />` styled in its host panel's neutral colors (matching sibling buttons like `Skip` or `Open IMDb`), highlights border + icon + text in `#39FF14` on hover, and flips to solid `#39FF14` with `#090118` text + `<Check />` (`Seen`) when active (last-session prompt fades out cleanly after turning green).
- **IMDb Links**: Always highlight in `#FFE600` yellow on hover; Watchlist browser film cells use a full-cell stretched link (`after:absolute after:inset-0`, `select-none caret-transparent`) with the `Mark`/`Seen` button layered above (`relative z-10`).
- **Utility vs. Hero Buttons**: Primary hero CTAs (`Spin the reel!`, `Enter Cinema`) use the Neon Glass Tube treatment (`.neo-btn-primary`: `#FFEBF4` white-hot pink glass-tube border + `#FF1E8A` neon bloom + 3D `#7A0B42` press lip + `Tilt Neon` `#EEFFE8`/`#39FF14` glowing text & reel icon); active toggled states (`Seen`, `Unseen Only`) use solid `#39FF14`; keep Settings/Query Constructor buttons calmer (`#00E5FF` outline/soft tint).
- **Zero Layout-Shift Noise**: Never flash transient `Loading...`/`Saving...`/`Updating...` labels or dynamically resize buttons (Watchlist browser sort stays `Sort ▾`, `<select>` uses `appearance-none` + `ChevronDown`).

## 3. Panel Identities & Distinct Cinema Motifs (Zero Repetition)
- **Main Stage (`#D946EF` Magenta)** = Closed Clapperboard (3 wide `#D946EF/22` opposing chevrons + matching left triangle hinge + `#FF1E8A` glass-tube subtitle).
- **Roulette (`#FFE600` Gold)** = Golden 35mm strip with sprockets rolling alongside frames; pockets cycle `Green → Cyan → Pink → Orange`, landing on the Gold winner → Golden Ticket (concentric masked notches + `#581C87` purple drop-shadow + warm yellow glow).
- **Marquee · Last Spins**: Persistent per-movie corporate color (`Yellow → Green → Cyan → Pink → Orange`) attached to each movie across spins.
- **Profile (`#39FF14` Green)**, **Cinematheque (`#FF1E8A` Pink)** (collection selector + `Browse` modal), **Active Watchlist (`#FF7A00` Orange)** (list name + owner header and vertical 35mm cells), **Last-Session Prompt (`#FF7A00` Orange + `#FF9E44` underlined link)**, **Favicon** (flat horizontal `#D946EF` 35mm strip, black sprockets, transparent center, `#39FF14` play triangle).

## 4. Layout Preservation & Scrollbars
- **No Unrequested GUI Changes**: Code refactors must preserve existing layout (`lg:grid-cols-[270px_1fr_310px]`) and visual appearance unless explicitly asked.
- **Never Visible Scrollbars**: Every scrollable container (`overflow-y-auto` / `overflow-x-auto`) must apply `.scrollbar-none` (`frontend/src/index.css`) so native browser scrollbars are never shown.
- **Downward Scroll-Cue Arrow**: Whenever a scrollable container or paginated list has more content below (`hasMore || !atBottom`), render a subtle bottom gradient fade and a downward arrow (`<ChevronDown />`) at the bottom edge (matching `WatchlistBrowser`, `TitleViewerModal`, and `AccountModal`), and hide it once all items are loaded and scrolled to the bottom.

## 5. Copywriting & Typography Conventions
- **Sentence case everywhere**: Use sentence case for page headings, section titles, FAQ questions, and CTA labels (e.g., `Ready to beat decision fatigue?`, `3 steps to export your IMDb watchlist`, `Try Guest Mode`) instead of Title Case. Only proper nouns (`IMDb`, `And... Rolling!`, `Guest Mode`, `Query Constructor`, `Neon Lobby`) are capitalized.
- **Brand Name Highlighted in Green**: Highlight `And... Rolling!` in `#39FF14` neon green (`font-semibold text-[#39FF14]`) in prose copy without underlining it, so it stands out as the brand name without looking like a clickable link.
- **Direct CTA Labels**: Keep button labels concise and timeless (e.g., `Try Guest Mode`, never `Try Guest Mode in 5s`).
- **Natural Human Copy**: Avoid em-dashes (`—`) and overuse of ampersands (`&`) in written text; use `and`, commas, or periods instead.

## 6. User-Focused Spatial Ergonomics
- **Minimize Cursor Travel & Never Stretch Small Toggles**: Never span `justify-between` control pairs across ultra-wide (`90vw+`) containers or stretch compact buttons (`Apply current filters`) to match long input widths. Place fixed short selectors (`All | Movies | Series`) on the **left** of the expanding search input (`flex-1`), and keep small action toggles (`w-fit`) tight beside their paired button (`Edit filters`, `Sort`) aligned on the left edge.
- **Browser-Style Tabs & Zero Heading Bloat**: Multi-mode modals (`Browse`) keep an `sr-only` dialog heading without redundant visible title/subtitle prose, placing compact browser-style connected tabs (`Catalog search`, `Browse watchlist`, `rounded-t-md border-b-0 -mb-px`) directly in the top bar with `X` on the far right, and keeping the search row above filter/selector rows.
- **Hero Content Safe-Zones over New Rails**: When buttons overlay corners of hero banners (`X` top-right, `+`/`-` bottom-right), preserve button positions and add right-side horizontal padding (`pr-14` / `sm:pr-14`) on hero text, chips, and synopsis rather than adding full-height side rails or shifting buttons.
- **Calm Opt-In Toggles & Umbrella Naming**: Heavy or subjective atmospheric effects (such as ambient projector beams) default **OFF** cleanly inside their themed border, and live in unobtrusive places (desktop corner icon-only button with explanatory `aria-label`/`title`, plus Settings) without noisy `ON`/`OFF` text pills inside content headers. Name views by their umbrella purpose once expanded (e.g., `Browse` instead of `Browse catalog`).
