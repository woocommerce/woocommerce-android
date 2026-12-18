# Store Design System Component Catalog

This catalog tracks Woo Mobile Design System i1 components for Android.

Production design-system foundations and components live in the Store-only `:libs:store-design-system`
module under `com.woocommerce.android.ui.compose.designsystem.*`.

When comparing catalog components to Figma, use [figma-navigation.md](figma-navigation.md) to
discover source pages and nodes from live Figma metadata instead of relying on local work notes.

The component catalog has three boundaries:

- Figma-backed public production APIs that Store screens may import from `designsystem.component`.
- Public adapter utilities that wrap Material 3 or platform primitives with Store Design System
  tokens, but are not one-to-one Figma components.
- Preview-only samples under `designsystem.preview` for catalog coverage while design, app-shell,
  navigation, or data semantics remain unsettled.

The module must not import app `R`, legacy app theme classes, app modifiers, Hilt, feature packages,
POS APIs, or `LegacyWooThemeWithBackground`.

## Figma-Backed Production API Scope

The current module exposes Figma-backed production Compose APIs for:

- Badges.
- Fill, Tonal, and Outlined buttons in medium and small sizes.
- Generic cells and settings rows; Figma `Cell Content` maps to internal row content styling.
- Checkbox, radio button, and filter chip controls.
- Horizontal and vertical dividers.
- Icon containers.
- Notice banners with optional leading icon, text action, and dismiss button.
- Anchored tooltips with automatic or preferred logical-side placement.
- Page headers.
- Controlled search fields.
- Label-only segment controls with two to five options.
- Modal bottom sheets with Woo-owned styling and caller-owned state/content.
- Top text tabs.
- Design-system top app bars with descriptor or scoped actions.
- Anchored overflow menus with design-system container and item styling.

Figma-backed production components must render correctly under the design-system root and must not
rely on static light fallback defaults. Non-migrated screens stay on the legacy root and should not
consume production design-system components until explicitly migrated. Production components read
foundation values through `WooTheme.*`. Prefer `WooTheme.radius` and `WooTheme.iconSize` for
design-system-owned shapes and icon sizes; use Material 3 defaults only where the Material component
API owns the internal behavior.

## Public Adapter Utility Scope

The module also exposes public utility wrappers that are useful for composing Figma-backed
components, but should not be cited as Figma-backed component implementations:

- Plain and outlined icon buttons. Figma has a `navigation-button` treatment; `WooIconButton` and
  `WooOutlinedIconButton` are Material 3 / token adapters used by page headers, top app bars, and
  screen-specific actions.
- Controlled switches. `WooSwitch` is a Material 3 / token adapter used by settings rows.
- Switch settings rows compose the Figma-backed cell layout with the `WooSwitch` Material 3 /
  token adapter.
- Linear and circular progress indicators. These are thin Material 3 wrappers scoped to Store Design
  System colors and sizing.
- `WooDesignSystemToolbar`, `Widget.Woo.DesignSystem.Toolbar`, and
  `ThemeOverlay.Woo.DesignSystem.Toolbar` are XML-facing toolbar bridge APIs for legacy-heavy
  screens that opt into design-system chrome.
- `Theme.Woo` maps both Android window and content background roles to the source-backed Section
  Background token. Child themes retain explicit overrides such as transparent windows.

## Module-Safe Port Decisions

The broad component branch predated the standalone module and included app-local conveniences. The
split module keeps the component API clean:

- Preview icons and component-owned search/close icons are module-local vector drawables.
- Component previews use `WooDesignSystemTheme` or `WooDesignSystemThemeWithBackground` from the
  library module.
- The Developer Options entry hosts the same module catalog screen through app-level navigation.
- The app-owned `LegacyWooThemeWithBackground` compatibility path is not ported into the module.
- `WooTopAppBar` is the single design-system top app bar for small, medium, and collapsible configurations.
  Material 3 owns its internal layout: small and collapsed medium content is 64dp high, and ordinary
  expanded medium content is 112dp high. Supporting text and larger fonts can increase the measured height.
  The caller supplies window insets; the component forwards them to Material without consuming them in an
  outer wrapper. Attach `nestedScrollConnection` to the scrolling container and use `expand()` for
  programmatic expansion. The divider appears only when content has scrolled underneath the bar.
  It exposes four overloads — fixed or scroll-behavior-driven, with a `String` or composable title — and all
  four share a single scoped `actions` builder: `WooTopAppBarActionsScope` extends `RowScope` and adds
  `IconAction`, `TextAction`, and `OverflowAction`, so standard and custom content such as counters, progress
  indicators, or anchored menus stay inline in source order. The `actions` parameter defaults to an empty
  lambda, so callers that don't need actions can omit it.
- `OverflowAction` renders the standard flat 24dp vertical ellipsis icon in a 48dp touch target, anchoring a `WooOverflowMenu`. The design
  system owns the anchor, so screens no longer wrap the trigger in their own `Box` to position the menu. Its
  `content` receives a dismiss callback; call it before running a selected action so the menu does not stay
  open behind a navigation.
- The app-owned legacy Compose `Toolbar` delegates to `WooTopAppBar` under a narrowly scoped
  `WooDesignSystemTheme`, so legacy-root screens adopt design-system chrome without a screen-root migration.
  The bridge keeps its existing overloads and forwards its `modifier` through the modifier-capable
  `WooDesignSystemTheme` overload, so layout contracts such as `RowScope.weight` still reach the parent. Its
  `actions` parameter is the same `WooTopAppBarActionsScope` builder, and raw Material `IconButton` calls
  inside top-app-bar action scopes are rejected by the `StoreTopAppBarIconButtonUsageRule` detekt rule.
  Material-themed screens fill design-system menus through the app-owned `WCOverflowMenuItem` bridge rather
  than importing the design system next to the legacy theme.
- Material retains its internal action-slot layout; `WooTopAppBar` places actions consecutively in a row.
  Standard icon actions use 24dp on-surface icons in 48dp interactive bounds, while text actions use the same
  on-surface action color. Conditional content that emits no child contributes no gap, and callers must not add their
  own spacing row.
- XML toolbar convergence is library-owned component infrastructure. The toolbar decorates rendered
  icon actions in place so inflated menus, collapsed `SearchView` triggers, title, navigation,
  overflow, and custom action-view ownership remain AppCompat-owned.
- Product-screen XML toolbar adoption remains migration work; the component split provides the bridge
  and catalog coverage only.
- App screenshot catalog wiring from the broad branch is not moved in this port. The module currently
  provides Compose preview coverage and an interactive Developer Options catalog; screenshot wiring
  can be added separately when the module has an approved screenshot-test setup.

### Button label policy

Button labels default to at most two lines and ellipsize any overflow. Set `maxLines = Int.MAX_VALUE` to allow
unlimited wrapping. This bounded default is an Android design-system choice: legacy WC buttons
and the JITM button before its design-system migration allowed wrapping without a line cap.

[Material 3 button guidance](https://m3.material.io/components/buttons/guidelines) generally calls for a
single-line label and says labels must not be truncated. Its
[accessibility guidance](https://m3.material.io/components/buttons/accessibility) asks authors to keep labels
concise enough to fit within two lines at 200% text size. The two-line default alone cannot guarantee that:
screens must allow more lines or reflow, shorten the label, or provide one-tap access to the full text when
truncation occurs. Vertical padding remains unchanged pending measured, per-size design guidance.
At 200% text size, the current no-icon Outlined Small JITM CTA uses two lines and ellipsizes at the 140dp
content width available inside a 320dp banner; narrower parent constraints can truncate it further.

## Preview Standard

Use `androidx.compose.ui.tooling.preview.PreviewLightDark` for design-system component previews.

Design-system component previews should wrap content in `WooDesignSystemTheme`. Full catalog and
foundation previews may use `WooDesignSystemThemeWithBackground` when a background surface is useful.
Migrate app screen previews separately; do not make the library depend on app preview annotations or
legacy app themes.

Design-system component previews should wrap content in `WooDesignSystemTheme`, not
`LegacyWooThemeWithBackground`. Migrated screen previews should cover the design-system root in light and
dark mode.

Preview coverage exists for the production components and for preview-only catalog samples. Screenshot
verification remains required for first-wave screens and high-risk component adoptions, but the
component split does not add module screenshot infrastructure.

## Status Values

- `production`: Stable API, visual states, accessibility behavior, and previews.
- `material_adapter`: Public Material 3 / token adapter; useful in DS composition but not a
  one-to-one Figma component.
- `not_public`: Search/discovery can find a source, but agents should not treat it as public
  production component inventory.
- `preview_only`: Implemented for catalog/design review only; not a reusable production-screen API.
- `needs_design`: Design source or promotion decision is not signed off.
- `needs_android_mapping`: Android API or Material 3 mapping is not resolved for production adoption.

## Catalog

| Component | Android API | Status | Notes |
| --- | --- | --- | --- |
| Badges | `WooBadge`, `WooBadgeTone`, `WooBadgeColors`, `WooBadgeDefaults` | production | Compact label badge with optional decorative leading icon and status tones including `NeutralOutlined`. Prefer semantic tones; use `WooBadgeDefaults.colors(...)` only when a feature must preserve an established custom palette. |
| Buttons | `WooFilledButton`, `WooFilledTonalButton`, `WooOutlinedButton`, `WooButtonSize` | production | Figma-backed Fill/Tonal/Outline treatments exposed with Material 3-aligned Filled, Filled Tonal, and Outlined API names. Supports optional leading icon, enabled/disabled state, medium/small sizes, a two-line default label limit with caller overrides, and 48dp touch target preservation. Use one Filled button per screen, Filled Tonal for alternatives, and Outlined for low-emphasis actions. |
| Cell | `WooCell`, `WooSettingsRow` | production | Surface Bright row shell with On Surface titles, On Surface Variant descriptions/slots, and a settings convenience. Keep one row-level action; avoid duplicate child semantics. Figma `Cell Content` maps to internal row content styling, not a standalone public API. |
| Checkbox | `WooCheckbox` | production | Controlled Material 3 checkbox wrapper. Caller owns label and group semantics. |
| Chip | `WooFilterChip` | production | Controlled filter chip with optional icons. Resting uses Surface Bright plus Tint On Surface 16; selected content uses On Secondary Container. |
| Divider | `WooDivider`, `WooVerticalDivider` | production | Thin divider wrappers using Tint Layers / On Surface / Opacity-16. |
| Icon Button | `WooIconButton`, `WooOutlinedIconButton`, `WooIconButtonEmphasis` | material_adapter | Public Material 3 / token adapters. Requires non-blank content descriptions. Figma has a `navigation-button` treatment for outlined navigation actions; the generic plain/outlined icon-button APIs are Android composition utilities. |
| Icon Container | `WooIconContainer`, `WooIconContainerTone` | production | Restricted palette-tone icon box, decorative by default unless a content description is supplied. |
| Notice Banner | `WooNoticeBanner`, `WooNoticeBannerTone` | production | Title/description banner with optional leading icon, text action, and dismiss button. Action label and dismiss content description must be non-blank and paired with their callbacks. Live-region behavior remains future work. |
| Progress Indicator | `WooLinearProgressIndicator`, `WooCircularProgressIndicator` | material_adapter | Thin Material 3 wrappers, including determinate progress coercion. |
| Radio Button | `WooRadioButton` | production | Controlled Material 3 radio wrapper. Caller owns label and group semantics. |
| Search | `WooSearchField` | production | Controlled Surface Bright search shell with optional clear/external actions, State On Surface 24 placeholder, active On Surface icons, and `surface.surfaceDim` inner field. Search orchestration remains screen-owned. |
| Section Header | No public API | not_public | Figma search may surface `section-header`, but its master lives in `Components Playground`, not on a promoted component page. Agents should ignore it for production inventory and API work for now. |
| Switch | `WooSwitch` | material_adapter | Controlled Material 3 / token adapter with minimum touch target. Figma does not currently expose a canonical `Switch` component in the Mobile Design System library. |
| Switch Settings Row | `WooSwitchSettingsRow` | material_adapter | Composes the Figma-backed cell layout with the `WooSwitch` Material 3 / token adapter. Keep one row-level toggle action and avoid duplicate child semantics. |
| Tabs | `WooTabRow`, `WooTab` | production | Surface Bright top text tabs with Tint On Surface 16 dividers; bottom tab bar parity remains preview-only and app-shell-owned. |
| Tooltip | `WooTooltipBox`, `WooTooltipAction`, `WooTooltipPlacement`, `WooTooltipState`, `rememberWooTooltipState` | production | Anchored inverse-surface tooltip with optional supporting text and one optional nonblank text action, automatic or preferred logical-side placement, viewport clamping, and a 200dp width cap. The action uses a transparent, leading-aligned button with On Inverted content and may wrap; activating it dismisses first and then invokes its callback. Other dismissal paths never invoke the action callback. An unusable preferred side always flips to its opposite before clamping. Material owns standard long-press, hover, keyboard-focus, popup, accessibility, outside-dismiss requests, and global one-tooltip coordination; callers may also drive persistent presentation through state. When positioning observes the anchor leave the viewport, the current presentation is dismissed, and returning the anchor alone does not show it again. The modifier applies to the anchor interaction wrapper. |
| Top App Bar | `WooTopAppBar`, `WooTopAppBarActionsScope`, `WooDesignSystemToolbar` | production | Surface Bright Android API for Figma's `Top Navigation Bar`. The scoped `WooTopAppBarActionsScope` builder is the single actions API, adding `IconAction`, `TextAction`, and `OverflowAction` while accepting inline custom counters and progress in source order; the component owns action spacing. The app-owned legacy Compose `Toolbar` exposes the same scoped builder through a narrow design-system theme bridge, while `WooTopAppBar` itself stays design-system rooted. `WooDesignSystemToolbar` applies matching XML chrome without replacing `MenuItem.actionView`, preserving `SearchView`, custom action views, ActionMode, collapsing behavior, overflow, and menu ownership. |
| Overflow Menu | `WooOverflowMenu`, `WooOverflowMenuItem`, `WooOverflowSubmenuItem` | production | Anchored dropdown that owns its expanded state, Surface Default container with a regular Outline Variant stroke, and item typography, with an error-colored destructive item variant and an optional trailing icon slot for menus that mark the selected entry. Items take an optional grey subtitle line and an optional selected check that marks single-choice options. `WooOverflowSubmenuItem` shows a row with a chevron; tapping it closes the menu and opens its options in a second popup at the same anchor, under a title-only header. Submenus can't be nested, and the menu always reopens at the top level. The caller supplies the trigger through a callback and receives a dismiss callback for the content, so the component owns the anchor and dismissal while the caller owns the action. Top app bars should use `WooTopAppBarActionsScope.OverflowAction`, which supplies the standard vertical ellipsis trigger; cards, banners, and list items keep the horizontal ellipsis. |
| Segment Control | `WooSegmentControl` | production | Controlled, label-only radio group for two to five nonblank options. The caller owns selection. Figma has no disabled variant, so Android uses established disabled state-layer/content tokens for the whole-control fallback. |
| Modal Bottom Sheet | `WooModalBottomSheet`, `WooModalBottomSheetState`, `rememberWooModalBottomSheetState`, `WooModalBottomSheetDismisser`, `rememberWooModalBottomSheetDismisser` | production | Narrow Store adapter with a Surface Bright container, On Surface content, 16dp top corners, no visible boundary, and a 32x4dp lowest-variant handle. The caller owns composition, state, dismissal, and content; the dismisser coordinates programmatic animated dismissal, while Material owns modal/platform behavior. |
| Bottom Tab Bar | Private catalog sample | preview_only | App-shell navigation ownership remains out of component split scope. |
| Table | Private catalog sample | preview_only | Explicit Surface Bright shell with a thin outer boundary and tint-layer row dividers. Requires data model, scrolling, sorting/selection, and accessibility semantics before a public API. |

## Production Checklist

Before a component is marked `production`:

- It uses `Woo` naming inside `com.woocommerce.android.ui.compose.designsystem`.
- It is in `:libs:store-design-system` and does not depend on the app module.
- It reads production foundation values through `WooTheme.*`, except where a Material 3 API owns
  internal interop behavior.
- It has light and dark previews through `@PreviewLightDark`.
- Required enabled, disabled, long text, large font, and RTL states are covered where applicable.
- Accessibility is reviewed: semantic role, label/contentDescription rules, disabled behavior,
  minimum touch target, and font-scale resilience.
- Its token usage is represented in `docs/design-system/token-map.md` when a source-backed token is
  involved.
- It does not depend on POS APIs or POS design-system concepts.

## Preview-Only Boundary

Preview-only components may exist only as private/internal catalog or preview implementations under
`designsystem.preview`.

Do not expose preview-only components as reusable public APIs. This keeps product-screen migrations
and AI agents from importing components whose API would encode unstable design, navigation, or data
semantics.

Bottom Tab Bar and Table remain preview-only. Segment Control and Modal Bottom Sheet are production
APIs and their interactive catalog examples must use the public components.
