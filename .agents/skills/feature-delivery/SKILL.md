---
name: feature-delivery
description: Detailed checklists for OWASP security reviews, documentation/learning updates, persistent implementation plans, and prompt enrichment. Load when planning or delivering a multi-step feature, or when crafting a feature prompt.
---

# Feature Delivery & Prompt Enrichment Checklists

## 1. Security First (OWASP — First Part of Every Feature Design)
Every feature design must start with an explicit OWASP threat/safety check before any code is written:
- **Fail-closed configuration**: Never fall back to hardcoded secrets or wildcard credentials-CORS in production (`APP_ENV=prod` must fail fast on missing `JWT_SECRET` or unsafe CORS).
- **Auth & Sessions**: Hash passwords with BCrypt (cost >= 12), store session JWTs in `HttpOnly` + `SameSite` (+ `Secure` over HTTPS) cookies, and return generic login errors to prevent username enumeration.
- **Authorization (OWASP A01)**: Enforce ownership/subscription checks in Application use cases on every read/write/delete path (default-deny).
- **Input, DoS & Headers**: Use parameterized queries only (jOOQ), cap request/upload sizes, rate-limit auth endpoints, and send standard security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Cache-Control: no-store` on auth routes).

## 2. Learning & Architecture Documentation
- **Learning guides**: Maintain `documentation/learning/` with clear explanations for every backend, Java 25, database administration, DevOps, and security concept implemented — covering **industry standard practices**, **why the chosen approach is preferred today vs. older/deprecated alternatives**, **what to look for when reviewing code**, and **further reading** links.
- **Architecture diagrams**: Keep architecture, module, and database diagrams in `documentation/` updated whenever modules, boundaries, or schema change.
- **Feature catalog & impact matrix**: Maintain `documentation/features.md` (atomic `F-XX` feature catalog) and `documentation/feature-dependencies.md` (cross-feature impact matrix) whenever a feature ships or changes scope, recording what it owns, what downstream features it affects, and what upstream features affect it.
- **User-State Backup/Restore Parity**: Whenever a feature adds or modifies any user-owned state (preferences, lists, tags, pins, status, ratings, reviews, votes, social/library data), update `ExportUserDataUseCase`, `ImportUserDataUseCase` (`UserBackupDocument` / `UserDtos`), and `AccountBackupRoundTripTest` in the same PR so user accounts stay 100% rebuildable.

## 3. Persistent Implementation Plans
- For any non-trivial or multi-step feature, **always write a concrete implementation plan artifact** on disk (with `RequestFeedback: true`) covering:
  - Schema changes
  - Affected modules and files
  - API contracts
  - Upstream/downstream impacts from `documentation/features.md` and `documentation/feature-dependencies.md`
  - Verification steps
- Write and get explicit user approval for the plan **before** creating a feature branch or writing code.
- Keep the plan on disk as the single source of truth so any agent or subagent can follow it without relying on in-memory conversation context.

## 4. Prompt Engineering & Context Enrichment
Whenever the user asks to craft or refine a prompt for a feature, phase, or task, enrich it with:
1. **Relevant Repository Documentation**: Explicitly point to `GEMINI.md`, `documentation/roadmap.md` (vision & *Why*), `documentation/features.md` (exact `F-XX` slice scope), `documentation/feature-dependencies.md` (upstream prerequisites & downstream blast radius), `documentation/target-architecture.md` (if architectural/schema), and the relevant `documentation/learning/` guides.
2. **Relevant Knowledge Fields & Best Practices**: Incorporate domain expertise appropriate to the task (e.g., digital marketing & technical SEO for growth/entry pages, UX/accessibility & color theory for UI, OWASP ASVS for auth/APIs, PostgreSQL/jOOQ modeling for schema work).
3. **Mandatory Workflow Guardrails**: Embed `GEMINI.md` Rules 1–3 (clarify requirements/tech/design first), Rule 5 & 9 (feature branch + SemVer on merge), OWASP check, documentation/learning/dependencies updates, and persistent plan artifact before coding.

## 5. Backend Query Push-Down & Domain/SQL Filter Parity
- **SQL Push-Down for Browsing**: Watchlist browsing (`GetWatchlistItemsUseCase.executePaged` / `GET /api/watchlists/{id}/items`) must push filtering, quick-search, sorting, and `LIMIT/OFFSET` pagination into PostgreSQL via jOOQ (`WatchlistQueryReadPort` / `JooqWatchlistQueryAdapter`) rather than loading entire watchlists into Java memory (`findByIds`), while keeping the Domain layer free of jOOQ/SQL imports.
- **Strict Domain/SQL Parity**: Every filter criterion, sort option, score-source fallback (`ScoreSourcePreference`), `excludeSequels` rule, `onlyOnMySubscriptions` check, and Query Constructor AST operator must behave identically in both the Domain (`Watchlist.filterItems` / `WatchlistItemSorter`) and the SQL push-down adapter.
- **Parity Test Requirement**: Whenever a filter field, sort mode, or Query Constructor operator is added or modified, update **both** implementations and add/update a PostgreSQL integration test asserting exact parity between the SQL adapter output and `Watchlist.filterItems` + `WatchlistItemSorter`.
- **Indexing & Parameterization**: Use parameterized jOOQ `Condition`s only (never raw string concatenation for user input) and back text/filter predicates with appropriate PostgreSQL indexes (`pg_trgm` GIN for `ILIKE` search, composite indexes for joins/filters).
