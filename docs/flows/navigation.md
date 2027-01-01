# Navigation migration and dating retirement

## November 2026 journey repair

See the [current navigation audit](../validation/navigation-flow/README.md) for
the complete findings, source commits, test evidence, and limitations. These
repairs preserve the approved visual designs and existing API contracts.

- Explore and read-only partner previews have visible Back actions. Preferences
  opened from Explore use a separate profile-detail destination; the Profile
  tab keeps its root entry and saved edits. Detail Back and system Back from the
  tab root confirm discarding unsaved edits; Keep editing retains the form.
  The [Edit Profile repair](../validation/profile-repair/README.md) moves Explore
  and notifications into accessible profile-toolbar actions; the shell no longer
  adds two text rows above that screen.
- Chat resolution/error states remain escapable. Plan/Challenge entries retain
  their origin when opening chat. Nested Questions routes carry their chat
  origin and return to the existing conversation. A new message target in the
  current conversation does not create a duplicate chat entry.
- List-origin Plan/Challenge details return to their list and reading position;
  directly opened details return to their originating screen. Question recovery
  closes before its parent on system Back.
- First partner acceptance preserves the confirmation/chat stack while fetching
  authoritative membership. Revocation, replacement, member changes and account
  changes still discard private saved entries. Process restoration checks the
  newly verified membership identity before restoring navigation.
- Profile and the first incomplete-registration step offer confirmed sign-out.
  Failed profile reads cannot submit a blank form. Saves serialize submissions
  and merge metadata into current credentials without replacing rotated tokens.

## Original migration record

Implementation date: 2026-10-01. Follow-up authorization: publish on
`codex/modular-navigation-retire-singles`, targeting `dev-core-architecture` in both repositories.

| Repository | Working branch | Starting HEAD |
|---|---|---|
| SriZan12/SriSu | dev-core-architecture | 00a198a3e579d32eeb578942bd2c86936257e2c5 |
| SrizanKhadka/SriSu | dev-core-architecture | 6433d60556d0c55e1ae06a1848e788c0fa487126 |

Both checkouts were clean initially. Live integration refs were verified separately:
frontend dev-new-theme `3fa6822ea05578d64cca8891c5e3fdb0a831897a`, backend dev
`ecc8592307114e7d154bda9612e6826e2ca8ba90`. Neither baseline was switched, reset,
merged or rebased. See [ADR 001](../architecture/decisions/001-navigation.md).

## Route migration inventory

| Previous entry | Owner/access | New contract/incoming action | Back/result/lifetime |
|---|---|---|---|
| AppRoot | App / resolved startup | BaseNavigation; actual App entry | State-driven security scope, no competing root |
| Onboarding, Space, Guest | Auth / signed out | Existing startup destinations | Persisted introduction; callbacks through startup |
| PhoneNumberScreen | Auth / signed out | AuthNavigation.Flow → PhoneNumberScreen | Leaving returns to recorded introduction |
| OTP | Auth / active challenge | PhoneNumberVerificationScreen, no OTP/token route args | One challenge-driven Back; flow VM |
| ProfileSetUp | Auth / incomplete profile | Name → gender → optional photo | Local wizard, server-derived resumption; obsolete ArrayDeque removed |
| Home | Home / complete individual profile | HomeNavigation.Home | Root, shared shell |
| Suggestions, filter, suggestion profile | Retired dating | Removed; no redirect to invitation acceptance | Old state namespace ignored |
| Explore tab | Couple discovery / authenticated | HomeNavigation.Explore via coupleProfileGraph | Existing public/permitted couple feed, individual Faves |
| Crushes / SingleConnection / JSON Profile | Retired dating | Removed | No executable dating network calls |
| Matches tab / LoveRequestScreen | Partner invitations / authenticated incl. unlinked | ChatNav.PartnerRequests, Home button | Existing sent/received lists retained under partner flow |
| FindPartner | Partner / authenticated incl. unlinked | ChatNav.PartnerFlow → FindPartnerScreen | Flow-scoped FindPartnerVM; phone lookup preserved |
| InviteSent, RequestReceived, YoureConnected | Partner / same flow | Typed object destinations | Finish child flow on acceptance; return to Home; stale callbacks ignored |
| ConnectionNav.Profile(JSON) from invitations | Partner preview / authorized existing flow | PartnerPreview(userId), ephemeral authorized preview in flow VM | No JSON route; recovery after missing flow data |
| ChatRoomScreen | Chat / authenticated | Retired; Home opens `CoupleConversation(roomId=null)` | Resolve only the authenticated user's active couple room |
| ChatScreen (no argument) | Chat / server-authorized room | `CoupleConversation(roomId?, messageId?, origin)` from Home, accepted invitation, profile or safe external link | Null resolves the active room; supplied UUID is validated and authorized by the Matrix bootstrap; entry-scoped draft/state |
| CoupleProfile(id,page:String,planId) | Couple Profile / explicit server capabilities | CoupleProfileDestination(id, section:CoupleSection, planId) | Entry VM; local section draft/Back/save; server persistence |
| Story, answers, song, interests, cover/position, date, sharing, plans, plan editor | Couple Profile / member or permitted visitor | Existing separate editors; public typed section intents | Existing confirmation modals stay local; no UI-only authorization |
| EditProfile | Personal account / authenticated | ProfileNav.EditProfile | Entry VM, existing persistence |
| InterestScreen(JSON catalogue/profile) | Personal account picker / same requester | InterestScreen(requester, requestId) | Bounded typed SavedStateHandle result; consume once; cancel without applying |
| Deep links/notification taps | App / gated | Strict custom-scheme parser + one pending target | Account/session-bound, deduplicated, no write side effects |

No implemented Moments/Sparks/Challenges screen graph existed outside Couple Profile
and the couple discovery/content flow. No placeholder destinations were manufactured.
Older personal DOB/zodiac/relationship registration screens had no call sites and
were removed with their unused wizard navigation. Personal fields/models/APIs remain.

## Backend retirement and compatibility

- `/api/social/connect-single/**`, `single-connection/**`, `user-suggestions/**`,
  `get-suggestion-profile/**` return authenticated HTTP **410**, with core-1
  `feature_retired` (not `cursor_expired`); legacy clients retain their normal error envelope.
- Removed dating ViewSets/discovery handlers, serializers, scorer/repository/constants
  and unregistered old chat sender/deleter/backup. Old dating seed command names now
  fail without mutating data.
- Current couple chat enters through the authorized Matrix-session endpoint and
  then uses the authenticated Matrix room for encrypted text. The legacy HTTP
  history, WebSocket mutation/delivery, and media-upload paths are retired and
  have no client fallback. A dating-only or former-couple relationship never
  grants Matrix room access.
- Historical SingleConnectionModel, foreign keys, migrations and BLOCKED records stay.
  Existing couple feed/Moments blocking rules continue to use those records. No user,
  relationship, message or preference table was deleted or backfilled.
- Personal preferences are preserved; the previously broad list is now owner-scoped.
  Individual profiles, unlinked accounts, invitations, Faves, Moments and couple
  publication consent retain their contracts.
- `contracts/core-1/routes.json` distinguishes current client calls, retired paths,
  and preserved legacy preferences. Backend is authoritative; frontend snapshot and
  generated fixtures were refreshed together. This remains additive for retained calls.

Roll out the backend retirement and new client together with an update notice for
old dating clients. Backend-first is compatible with retained auth/couple/chat calls;
old dating actions intentionally stop with 410. There are no new migrations and no
production/server changes were performed. Pushing would not constitute deployment.

## Design and platform scope

Existing shell components/theme/icons are reused. Figma page `1:4` was re-requested;
the connector returned its Starter-plan limit. The supplied Couple UI final board and
existing implementation remain references; no new frame fidelity or modified Figma
is claimed. Tab removal is product retirement, not a new visual design.

Back gestures, cancelled predictive gestures, keyboard/safe areas, accessibility and
large-text behavior on physical devices require manual validation. Existing rendered
Couple Profile tests continue; native unit execution does not establish gesture UX.

## Validation record

Baseline: Android unit tests and iOS shared compilation passed; backend 158 tests passed
with 11 SQLite skips. Final outcomes are below. Tests use synthetic accounts and
isolated databases only.

Initial migration compilation exposed stale imports/callback signatures; fixed.
A new membership test initially used an incomplete-profile fixture, correctly remaining
outside MAIN; changed to a complete synthetic profile. The initial Native link command
could not find the simulator SDK under default xcrun; command-local DEVELOPER_DIR fixed
it. No tests/permissions were disabled to obtain a pass.

### Final checks (2026-10-01)

Gradle commands used `JAVA_HOME=/Applications/Android Studio.app/Contents/jbr/Contents/Home`.
Native/Xcode commands additionally used `DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`.

| Command / check | Actual outcome |
|---|---|
| `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug` | **Passed**: 108 tests, 0 failures/errors, 1 skipped; Android APK built. The opt-in transport integration is skipped without its temporary server and was run separately below. |
| `./gradlew :composeApp:iosSimulatorArm64Test` | **Passed**: 84 tests, no failures/errors/skips; concrete typed routes execute on Kotlin/Native. |
| `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -destination 'generic/platform=iOS Simulator' -derivedDataPath /tmp/srisu-navigation-xcode CODE_SIGNING_ALLOWED=NO build` | **Passed**: actual iOS app including Swift URL adapter. Built Debug plist contains the `srisu` scheme. |
| Backend `.venv/bin/python tools/auth_postgres_tests.py --postgres-bin /opt/homebrew/opt/postgresql@17/bin` | **Passed**: 163 tests, no skips, disposable PostgreSQL database. |
| Backend `.venv/bin/python tools/workspace.py check` | **Passed**: Django system checks. |
| Backend `.venv/bin/python tools/workspace.py migrations` | **Passed**: no model changes requiring migrations. No production migration applied. |
| Backend `.venv/bin/python tools/check_core_contracts.py` | **Passed**: schema and 15 shared fixtures. |
| `python3 tools/core_contracts.py --backend ../SriSu-backend` | **Passed**: paired snapshots/fixtures match. |
| `python3 tools/core_integration.py --backend ../SriSu-backend` | **Passed**: real KMP–Django loopback HTTP/WebSocket integration; temporary server and credentials removed. |
| `python3 tools/theme/check_theme.py` | **Passed**: 96 Figma colors, 24 M3 role pairs, required contrast checks. |
| `git diff --check` in both repositories | **Passed**. |
| Manual Android/iOS gestures, predictive-back cancellation, accessibility, keyboard and safe-area UX | **Not run** on physical devices. Build/unit success does not establish these behaviors. |
| Figma live frame inspection | **Blocked** by connector Starter-plan call limit. |
| Push-provider delivery / verified HTTPS links | **Not run**: provider/domain setup is absent; only custom-scheme adapters and shared entry policy are implemented. |

Core contract digest: `4832be95e15b6c44d642fe1a4a5481b500f76e9a92ce7e69d4b34a2900e892d0`.
Navigation tests cover duplicate/late callbacks, distinct resource entries, tab state,
entry VM disposal, library restoration, scoped picker results, external delivery,
same-account session replacement, membership recovery and chat isolation. Backend
coverage includes retirement errors, preserved historical records, rejected dating-room
access and personal-preference ownership. This is not a claim of every journey being
manually exercised against a deployed backend.

The new feature branches are based on the starting HEADs above. PRs target
`dev-core-architecture`; the integration branches are not modified. Publication
does not deploy the changes. No deployment or production migration was performed.

### Encrypted chat consolidation (2026-10-10)

Home, member-profile messaging, partner acceptance and allowed chat links now use
the encrypted `CoupleConversation` route. Plan and Moment cards preserve typed
feature navigation; completed partner flows are removed before entering chat.
The navigation state remains scoped to the current session and couple membership.
See [the consolidation record](../integration/core-consolidation.md) for preserved
source commits, conflict decisions, paired PRs and validation limits.


## Floating Home navigation follow-up (2026-10-23)

The Home/Profile shell now uses the browser-visible Figma Home reference
(`LztysD1YvINX7RwZpnhhTt`, page `1:3`): Home, Chat, Profile in an inset pill.
Home and Profile retain saved tab entries through `AppNavigator.switchTab`.
Chat uses `AppNavigator.open` with the existing `ChatNav.CoupleConversation`;
the conversation hides bottom chrome and Back returns to its originating root.
Explore remains available from Home's Explore Moments action as a pushed screen
with a back action and system-bar padding. No Matrix/permission/room-resolution
logic changes. `NavigationOwnerTest` covers chat-return ownership, hidden chrome
on detail routes, and discovery returning to Home. Exact Figma metadata/assets
were quota-blocked; Material icons and existing accessible theme tokens are used.
See [Moments follow-up](moments.md#gallery-multi-selection-and-bottom-navigation-2026-10-23)
for builds, renders and platform coverage.

## Explore shell update — 26 October 2026

The root bar now orders Home, Explore, Chat, Profile. Explore uses the existing
`HomeNavigation.Explore` route and saved-tab navigation through AppNavigator. Home's
Explore shortcut selects that same tab. Profile/Moment detail pushes preserve the root's
selection and list position on Back; Chat remains full screen so bottom chrome never
covers its composer. The pill adapts its horizontal padding for larger text to keep the
four labels on one line; complete labels remain in accessibility semantics.

Explore uses its own feature ViewModel and the shared account-scoped FaveStore, also used
by Couple Profile. See the [Moments/Explore flow](moments.md#explore-and-personal-faves--26-october-2026)
and [validation](../validation/explore/README.md). Historical inventories above describe
the migration at that date, not the current feature coverage.


## Home integration — 9 November 2026

The bottom tabs are now Home, Questions, Moments and Profile. Home and Moments both open Chat from the top right. Questions reuses Spark catalogue/current/history; Explore remains reachable from Profile and unpaired Home. Unpaired Chat enters partner linking. Home → feature → chat keeps the originating feature on the back stack. See [Home couple space](home-couple-space.md).

## Photo, interest and loading repair (2026-11-22)

See [the local repair handoff](profile-onboarding-loading-repair.md) for prepared-photo uploads, interest catalogue/save behavior, shared back controls and Home skeleton verification.

## Tab entry and recovery

- Moments → You two keeps a fresh matching gallery visible during background refresh.
  On first entry or after expiry, show progress until a result is available. A failed
  request shows its error. A completed response missing the expected couple offers
  refresh. An unlinked account still follows the partner connection flow.
- Profile keeps its normal toolbar while loading and retrying. Sign out stays below
  Update Profile on success. If initialization fails, Retry and Sign out are available
  together in the recovery view. Signing out still requires confirmation.
