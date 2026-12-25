# Android UI notes: Anvil comparison, text wrapping and languages

Reference: Anvil (`NoahSKipp/Fitness`, `apps/web/src/index.css`, `components/ui/primitives.tsx`).

## What Anvil does well (worth borrowing)

- **Tokens only.** Components use named surface/ink/accent tokens, never raw hex. Surfaces are told apart by tone
  (well, canvas, surface, raised), not outlines. GuildGain mixes Material roles with ad-hoc colors (e.g. `AmberXp`).
- **One accent, used sparingly.** Orange marks only "live" state (running workout, today). In GuildGain the primary
  color is used on most chips, buttons and highlights, so nothing stands out.
- **Condensed display face for numbers/titles, one sans for everything else.** Mono is reserved for real code.
  GuildGain used `Monospace` for label styles; it is about 15% wider than sans and wraps first when text grows.
- **Tight corners on data, soft on pressables** (radius 4-10 px for rows/cards, larger for sheets). GuildGain uses
  14-24 dp everywhere.
- **Shared primitives** (`PageHeader`, `SegmentedTabs`, `EmptyState`, `Modal`, `Toggle`) so every page looks alike.
  GuildGain has `AppTopBar` now; tabs, empty states and list rows are still hand-rolled per screen.
- Motion tokens (`fade-up`, `pop-in`, press-scale, reduced-motion respected) and skeleton loaders instead of spinners.
- Appearance is user-selectable (accent colour); GuildGain now also supports phone (Material You) colors.

## Text wrapping: findings

- 462 `Text(...)` calls have no `maxLines`/`overflow`; about 1/3 interpolate user data (names, usernames, tier names).
- The guild detail screen had 5 fixed-width tabs and the Guilds screen 3, with labels like
  "Friends (12) · 3 new" that wrap mid-label in narrow widths or longer languages.
- Mono label styles widened short labels. Several chips and subtitles join facts with " · " in one string,
  which breaks at arbitrary points.

Done in this change: typography now uses `Hyphens.Auto` + `LineBreak.Paragraph`; label styles are sans;
guild detail tabs scroll (no truncation); Guilds tabs are single-line with a badge for pending requests;
list-row subtitles (members, usernames, levels, roles, tiers) are limited to 1-2 lines with ellipsis.

Still to do: audit the remaining ~440 texts, prefer `FlowRow` for chip groups and metadata, use
`Modifier.weight(1f)` on the text inside any `Row` that also has a trailing button, and give buttons
`maxLines = 1` plus a `widthIn(min=...)` instead of fixed widths (27 fixed `.width(N.dp)` usages).

## Languages

- There are **zero** string resources: all ~270+ literals are inline in Compose code, so the app cannot be translated.
  Anvil only localizes its widget strings (`values-de`), not the app UI either.
- Plan: (1) move strings to `res/values/strings.xml` screen by screen with `stringResource`/`pluralStringResource`
  (counts such as "N members" need plurals); (2) add `values-de`; (3) add `res/xml/locales_config.xml` +
  `android:localeConfig` so Android 13+ shows a per-app language picker, with an in-app picker via
  `AppCompatDelegate.setApplicationLocales` for older versions; (4) format dates/numbers/currency with the locale
  (`NumberFormat`, `DateTimeFormatter.ofLocalizedDate`), never string concatenation; (5) test with pseudo-locales
  (`en-XA`) and font scale 1.3-2.0 to find overflow before translators do. The server's error messages are English
  only and also need codes the client can translate.
- German runs about 30% longer than English; budget for it (e.g. "Mitglieder", "Wettbewerbe", "Einstellungen").
