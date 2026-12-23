# SriSu Compose design system

Source: [Srisu → Design System](https://www.figma.com/design/LztysD1YvINX7RwZpnhhTt/Srisu?node-id=0-1),
inspected 2026-09-20. `figma-spec.json` preserves every written specification on that page,
including all swatches, scales, component variants and usage notes. The inspected page consists of
frames, with no local variables, text styles or component sets; the documentation supplies the token
names.

## Theme entry point

`SriSuTheme(darkTheme = isSystemInDarkTheme(), useSerifHeadings = false)` wraps `AppRoot` on Android
and iOS. Dynamic wallpaper colors are intentionally absent. `AppTheme` remains a small compatibility
wrapper for previews. Shared components inherit the surrounding theme rather than installing their
own theme.

Fonts live in `composeApp/src/commonMain/composeResources/font`, the Compose Multiplatform
equivalent of Android `res/font`. This makes the same bundled fonts available on both platforms
rather than introducing Android-only resource references into shared code. Satoshi Regular 400,
Medium 500 and Bold 700 come from Fontshare's official archive; Instrument Serif Regular 400 comes
from Google Fonts. Their licenses are included here. Existing Poppins resources are no longer
selected by the theme.

## Fidelity decisions

The page's written specification and rendered sample disagree in a few places. Written semantic
tokens and annotations take precedence, as required by the design-to-code workflow:

- Success is documented as `#3F9B65`; its fill is `#3F9B66`.
- Backdrop is documented as `#2C2C2A` at 45%; its rendered fill uses `#2D2C2B` at 45%.
- Typography explicitly describes **Satoshi as default** and **Instrument Serif as an optional
  pairing**. The current Figma preview has the serif pairing enabled. The default app uses the
  documented Satoshi scale. Set `useSerifHeadings = true` centrally to reproduce the serif preview:
  regular weight, 1.1 line height and −0.01em tracking for display/headline roles. UI titles and
  controls stay Satoshi.
- Specimen-board Menlo labels and the iOS SF Pro status-bar sample are documentation/system chrome,
  not the app's body font.
- The shared floating field uses a scoped M3 Typography with the component’s documented 17/13-point
  input/label sizes, preserving the global 16/14/12 body scale. It uses M3’s animated label, a
  minimum 64 dp field height, 12 dp corners and the specified caret/focus/error/disabled tokens.

## Material role mapping

| Figma token                   | Compose role                                           |
|-------------------------------|--------------------------------------------------------|
| background / field-background | surface, background, surfaceContainerLowest            |
| foreground                    | onSurface, onBackground                                |
| accent / focus                | primary                                                |
| white action content          | onPrimary                                              |
| surface (cards, rows)         | surfaceContainer, surfaceContainerLow                  |
| surface-secondary             | surfaceVariant, surfaceContainerHigh, primaryContainer |
| together-soft / moment        | secondaryContainer / secondary                         |
| Spark / light Spark           | tertiary / tertiaryContainer                           |
| muted                         | onSurfaceVariant                                       |
| border                        | outlineVariant                                         |
| driftwood                     | outline                                                |
| danger                        | error                                                  |
| backdrop                      | scrim; sheets use colorScheme.sheetScrim               |

Activity, status and illustration tokens extend `ColorScheme`, e.g.
`MaterialTheme.colorScheme.success`, `.onSuccess`, `.spark`, `.ask`, `.planner`, `.moments`,
`.reminder`, `.caret`. All seven complete brand ramps are retained with activity-based names in
`Color.kt`. Photography uses `.mediaBackground` / `.onMedia`, which intentionally stay a contrasting
pair in both modes. Artwork colors are retained exactly rather than automatically recoloring bitmap
assets.

Figma specifies only light mode. Dark role pairs are derived with the official Material Components
1.12.0 `TonalPalette` HCT implementation from the corresponding brand seeds.
Primary/secondary/tertiary/error use tones **80/20**, containers **30/90**; warm neutral surfaces
use **6/90**, and surface containers use **4/10/12/17/22**. Neutral variant roles use **30/80**.
This is a derived dark theme, not a designer-provided dark mode. `GenerateTones.java` and
`hct-tones.json` record reproducible inputs and outputs. No new runtime color-library dependency is
required.

## Typography mapping

| Figma               | M3             | Size / line height / tracking (sp) |
|---------------------|----------------|------------------------------------|
| Display LG          | displayLarge   | 72 / 79.2 / −2.16                  |
| Display             | displayMedium  | 52 / 58.76 / −1.56                 |
| Heading LG          | displaySmall   | 40 / 51.6 / −1                     |
| Heading             | headlineLarge  | 32 / 41.6 / −0.8                   |
| Heading SM          | headlineMedium | 24 / 31.92 / −0.6                  |
| Subheading          | headlineSmall  | 20 / 26.6 / −0.5                   |
| Section title       | titleLarge     | 20 / 26.6 / −0.5, bold             |
| Card title          | titleMedium    | 16 / 24 / −0.16, bold              |
| Small UI title      | titleSmall     | 14 / 21 / −0.14, medium            |
| Body                | bodyLarge      | 16 / 24 / −0.16                    |
| Body SM             | bodyMedium     | 14 / 21 / −0.14                    |
| Caption             | bodySmall      | 12 / 18 / −0.12                    |
| Large button        | labelLarge     | 16 / 24 / −0.08, bold              |
| Medium/small button | labelMedium    | 14 / 20 / −0.07, bold              |
| Eyebrow             | labelSmall     | 12 / 18 / 1.44, bold               |

## Shapes, spacing and components

M3 shapes are **4, 8, 16, 24, 32 dp** from extraSmall through extraLarge. Figma has seven shape
tokens, so the remaining exact **12 dp field** and **50% pill** are semantic `Shapes.field` and
`Shapes.pill` extensions in `Shape.kt`. All rounded-corner construction stays there. M3 sheets
inherit the 32 dp extraLarge top corners. Avatars retain CircleShape.

`MaterialTheme.spacing` exposes the 4/8/12/16/20/24/32/40/48/64 scale plus the specified 28 dp
section gap. Existing padding/gap uses of these values are migrated without changing content
dimensions indiscriminately. Screen gutters and primary action areas use the 20 dp token. Remaining
image sizes, positioning and feature-specific geometry are not spacing tokens.

`SriSuButton` implements all seven documented variants and three visual sizes: 32/36/40 dp, pill
corners, 12/16 dp horizontal inset, 45% disabled opacity and 14% soft-destructive fill. Existing
shared button entry points reuse it. M3's minimum interactive area and text growth remain enabled
for accessibility, so a button may occupy more layout height than the Figma specimen's visual
height. All feature layouts and navigation behavior are preserved; this is a theme migration, not a
rebuild of the Figma product screens or illustration assets.

## Verification

Run `python3 tools/theme/check_theme.py` for documented palette coverage, paired-role contrast, HCT
derivation and raw-token regressions. Compile with
`./gradlew :composeApp:compileDebugKotlinAndroid :composeApp:compileKotlinIosSimulatorArm64`.
Android Studio theme previews are in `ThemePreviews.kt`.

Sources: [Material HCT color schemes](https://github.com/material-foundation/material-color-utilities/blob/main/concepts/dynamic_color_scheme.md), [Satoshi](https://www.fontshare.com/fonts/satoshi), [Instrument Serif](https://github.com/google/fonts/tree/main/ofl/instrumentserif).


## Chat-only Pure variant (2026-10-28)

The user-approved `srisu-chat-options.html` Pure preview overrides the older thread
styling for this conversation variant. [Reference and checks](../validation/chat-pure/README.md).
`ChatTheme.kt`, `PureChatTokens` and the local Pure typography/outlined icons contain
its values. The global SriSu palette, typography and component shapes are unchanged.
Light colors: white background, `#F2F3F5` incoming/composer, `#2C2E34` outgoing,
`#252629` text, `#707278` metadata on white, `#F7F5FB` Spark, `#6A587E` Spark accent.
Muted text on gray/lilac surfaces uses derived `#6D6F75` to meet 4.5:1 contrast;
the reference's `#707278` is only 4.33:1 on gray. Dark colors come from the same
approved preview. No new global color role or Figma synchronization is implied.

All six chat presets now use Pure's structure, chat typography and outlined controls.
`ChatColors.pure` selects color treatment only; it no longer selects a separate
layout. Existing non-Pure light/dark swatches and gradients are unchanged. Header
presence and the temporary partner typing bubble are intentional requested additions
to the original preview. See [palette renders and activity checks](../validation/chat-pure/activity/README.md).

The approved illustrated Quick Share follow-up adds `ChatShareTokens` and local
`chatShareTypography` for the attachment sheet. The generated atlas is bundled as
`chat_share_illustrations.webp`; artwork keeps its own colors in all chat palettes.
Surface, text, dividers and close control use the selected chat theme. This is an
intentional user-approved extension, not a new Figma export or global icon system.
See [the exact reference and verification](../validation/chat-pure/quick-share/README.md).

The approved Palette grid theme picker uses `ChatAppearanceTokens` and local
`chatAppearanceTypography`. Its neutral chrome is Pure; swatches and the live
preview are calculated from the original app base scheme before the picker theme
is installed, preserving all six preset colors. Short labels are presentation-only;
stored IDs and global theme definitions remain unchanged. See [the reference and
checks](../validation/chat-pure/theme-picker/README.md).


## Home couple space (2026-11-09)

The approved four attachments and Stage 2 preview define a Home-scoped light
composition in `HomeCoupleSpaceTheme.kt`: white canvas, lilac question, warm rows,
pastel counters, Satoshi typography and native illustrative artwork. This is an
intentional user-approved override of the older Figma Home frames, not a global
palette or chat-theme rewrite. Question text uses measured balanced wrapping.
Content heights grow, controls wrap, and the floating bottom navigation reflows
at large text. See [design provenance](../design/home-redesign/stage-3.md) and
[native validation](../validation/home-couple-space/README.md).

The 11 November refinement reduces accumulated padding and visual control sizes:
22 dp gutters (17 below 360 dp), 90 dp portraits (76 on compact phones), 11 sp
secondary text, a 27 dp default date pill inside a 48 dp touch area, and compact
20 dp navigation icons. The partner link is a dashed quadratic arch, as requested
in the approved attachments. It joins the inner portrait edges and moves below
the pair at enlarged text. These are adaptive dimensions, not a whole-screen
scale transform; text scaling and content-driven heights remain enabled.

Follow-up QA keeps the portrait pair aligned independently of wrapping status
and Moments labels. Question artwork yields its column if the measured text
would exceed three lines beside it; the text remains complete at the requested
font scale. The default short-question layout is preserved. See [UI QA](../validation/home-couple-space/ui-qa-2026-11-11/README.md).

## Duets · Lovebirds

The approved interactive study replaces the original board on page `1:6`.
The local `duet_*.png` files are transparent exports of the study's six original
bird illustrations, tab glyph and separate boat and heart layers, plus light and
dark lake backgrounds. The browser grain filter was omitted. The hero preserves
the 390 × 218 composition and uses the device motion scale. Keep the app's
existing bottom bar, native insets and recovery access. Large type uses two mood
columns and a scrollable seal notice. See [Duets](../flows/sparks.md).

## Original Questions (page 1:6)

`QuestionsStyle` scopes the approved Questions layout to white/lilac/warm surfaces,
Satoshi typography and compact rounded geometry, reusing `HomeSpace` colours and
existing couple artwork. It does not change Chat palettes or global theme roles.
Values are measured estimates from the rendered Figma and approved Stage 1 study;
Figma export quota prevents exact token/artwork parity. See `docs/flows/sparks.md`
for the frame map, responsive behaviour and intentional scope adaptations.


## Dark surfaces and selection (2026-11-25)

Home/Questions no longer install a light-only scheme. `HomeSpace` resolves its
palette from the active Material theme, so explicit Appearance choices and OS
changes both propagate through the screen, sheets, skeleton and bottom navigation.
The approved light palette and layout remain unchanged.
Home overlays explicitly align their Android window icons with the effective app
appearance, including a dark app on a light-mode phone.

Derived dark tokens use warm charcoal: canvas `#141312`, rows `#211F1E`, question
surface `#2E2A28`, text `#ECE9E6`, secondary text `#BDB7B2` and a restrained warm
accent `#E2C6B0`. Topic/counter surfaces retain very subtle category tints. Existing
illustrations keep their artwork colours independently of UI surfaces.

`selectedSurface` / `onSelectedSurface` and `sriSuFilterChipColors` provide neutral
dark selection for Settings Together, countries, Moment audience/crop, interests,
Plans and Challenges. Unread notifications use `surfaceContainerLow` with their
existing unread dot. Light treatment, semantic activity icons and saved Chat
palettes are preserved. Global HCT role derivation is unchanged.

This is an intentional requested dark-mode refinement, not a Figma dark export.
A fresh read of design-system node `0:1` was blocked by the Figma tool quota.
The surface hierarchy follows [Material colour roles](https://m3.material.io/styles/color/the-color-system/).
See [native verification](../validation/dark-mode-2026-11-25/README.md).
