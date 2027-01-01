# Home — Between Us

The approved updated Between Us demo supersedes the older Figma Home page
`1:3` and [Stage 3](../design/home-redesign/stage-3.md) layout. The implementation
started at frontend `ceea303e` and backend `1d07c531`. The integration base
is frontend `faa5604` on `dev-core-architecture`. The matching backend
change is `8d47b05`. The layered illustrations and glyphs in
`composeResources/drawable/between_*` were exported directly from the demo.
All names, counts, photos, times and text come from the signed-in account.

## Composition and entry points

1. The heading opens the couple profile. The bell opens the notification inbox.
   Chat uses the existing unread count and opens the conversation. Without a
   partner the heading and Chat offer linking. The solo scene retains pending
   invitation review and public discovery.
2. The left bubble and bird edit your status. The right side opens chat and may
   offer an editable greeting on special days or when your partner misses you.
   A matching pair of “Miss you” statuses brings the birds together.
3. Tap or swipe Question, Moment and Message independently from the wallpaper.
   Question uses the existing Spark flow and never retrieves hidden answers.
   Moment prefers the partner’s first unopened item, then an active one, then
   the viewer’s own. Previewing does not send an opened receipt. Reply uses the
   Moment reference and couple ID. A fresh empty slot opens the composer.
   Message shows the latest eligible local preview and opens its chat event.
4. All plans opens the agenda directly. Ideas remains available in the agenda
   and through the idea shortcuts on Home. The illustrated ticket
   opens the real plan. Discuss uses its Matrix card event when available,
   otherwise offers a plan-related draft. The reminder bell is personal.
   Pending proposals retain explicit acceptance and editing controls.
5. The challenge row opens the existing challenge or catalogue. The three
   statistics open the profile, questions and plans. Counts mean days together,
   revealed questions and completed plans. Add Moment and Plan a date open the
   existing editors. Home uses the same bottom navigation as the other tabs.
   The status bar and heading share one animated sky colour. Moon garden and
   Lantern night fade from a lighter sky in light mode to keep system icons legible.

## Occasion and motion rules

The opt-in query `GET /api/social/couple-status/?couple=ID&occasions=1` returns
flags to active members. The old response stays unchanged for older callers.
Use the shared daily-question timezone or UTC before assignment. Both birthdays
can be celebrated together. Birthdays take priority over an anniversary, then
Valentine’s Day, then everyday scenes. February 29 uses February 28 in short
years. A partner can infer the birthday from the scene, but no birth date,
birth year or age is transmitted to Home. No new push, migration or background
scheduler is required. Deploy the backend first to support the added presets.
An older server without flags falls back to the everyday deck.

The wallpaper crossfades every eight seconds while visible and resumed. Swiping
or pressing an arrow pauses rotation. Play resumes it. A zero system motion
scale disables autoplay. The selected note is never advanced automatically.
A short viewport or enlarged text lets the header scroll away. Text wraps and
the counters stack at large font scales. The approved preview used synthetic
examples. The app keeps local time-zone information, explicit plan actions,
unavailable and retry states and existing accessibility accommodations.

## State and interaction contracts

| Area | Rule | Action and return |
| --- | --- | --- |
| Daily question | One shared slot, stable couple timezone; unfinished carries until answered by both or skipped; completed/skipped remains for that day; catalogue revisits are labelled | Existing answer/reveal/skip flow; contextual chat retains the originating feature in the navigation stack |
| Private status | Optional preset, author-only, expires after 24 server hours; no public-profile mood change | Save/clear with revision and retry ID; refresh partner state while Home is visible |
| Shared updates | Question, Moment and Message have independent destinations | Message opens its event in chat; Spark opens its own question |
| Quiet day | Requires fresh sources; unavailable sources are not interpreted as no activity | Thinking of you and Ask offer editable chat drafts |
| Coming up | Today agreed → future incoming → next agreed → outgoing → mutual idea → partner idea → own idea → empty | Incoming acceptance is explicit; pending reschedules retain the original agreed time; unresolved expired invitations remain reachable through requests |
| Shared idea | Coffee/Walk/Movie saves an unscheduled original-couple idea; one open idea per author | Me too/undo records interest only; both interested opens the existing date/time editor; saving creates a separate Plan invitation |
| Reminder | Existing personal device reminder, never a promise to remind both partners | Existing permission/scheduling feedback; no success until scheduling succeeds |
| Challenge | Active or last completed real challenge | No invented weekly release or deadline; Choose another opens the catalogue |

Shared ideas have no new push-notification channel in this release. The partner
sees them when Home refreshes. A Nudge opens a generic Plan-related chat draft;
it does not currently attach a specific Plan reference.

## Empty, stale and failure states

- Unpaired: own identity, connection action and existing invitation flow. No
  invented partner, anniversary, couple counters or conversation history.
- Sent/received invitations: distinct pending states and existing review/cancel
  paths. An incoming invitation is never accepted by opening Home.
- Newly connected: missing date/status remains a prompt, with empty history and
  a first shared question when the Matrix relationship epoch is ready.
- Initial loading, recoverable failure and a genuine empty response are separate.
  Partial feature failures retain labelled last-synced data and offer retry.
  Unknown counters show an em dash, not zero.
- Authentication/authorization loss clears private projections. Session,
  relationship and generation guards reject late callbacks. Original membership
  audience checks remain server-side.
- Pending mutations retain the exact operation ID, values and account/origin/
  member scope across recreation. Uncertain results can be retried; conflicting
  revisions require fresh state. Independent mutation groups can still proceed.
- Restored chat text/reply/Moment context is never silently replaced by a Home
  suggestion. Explicit Keep/Append/Replace handles the conflict; replacement
  clears the old context and the existing byte limit remains enforced.
- Chat and Plan editors apply keyboard edits immediately. Delayed screen-state
  acknowledgements must not erase newer typing, move the caret, or cancel an
  active IME composition. Explicit draft replacement and successful-send clearing
  still update the editor; existing character/UTF-8 limits remain enforced.

## Matrix and privacy

Home obtains a summary lease rather than the foreground chat owner. It never
marks the room read, closes another owner's room, or uploads message previews to
Django. The local summary excludes own messages, reactions, deleted events and
Plan/Challenge reference cards. The Message tab uses an unread indicator.
Home and Moments both show the incoming message count on the Chat icon.
The count uses the nearest local Matrix read receipt in timeline order and
saturates at 99+. If the receipt is older than the visible page, only the count
window expands (up to 2,000 events). Missing keys or an unresolved gap suppress
the number until the count can be verified.

Leaving Home releases only its own summary. An active conversation remains the
owner; after it closes, a still-visible summary may resume. The existing Matrix
encryption, upload, playback, reactions and reply paths remain in Chat.

## Previous checks

The [13 November installed-app follow-up](../validation/home-couple-space/device-qa-2026-11-13/README.md)
records keyboard, scrolling, accessibility-text and draft-return checks, including
the fix for rapid input lost through delayed model acknowledgements.

## Loading skeleton update (2026-11-22)

Initial and section loading now use matching Home placeholders with shared foreground-only shimmer and a static reduced-motion state. Existing content remains during refresh. See [implementation and verification](profile-onboarding-loading-repair.md).

## Manual refresh (2026-11-25)

Pulling down at the top of Home calls the existing refresh pipeline. The header
has no refresh button. The gesture works on paired, unpaired and recoverable
failure states; normal scrolling takes precedence until the list reaches the top.
An accessibility action also exposes Refresh Home without a visible control.
Initial loading uses the matching header skeleton. Only a deliberate pull or the
accessibility refresh action shows the compact indicator below the safe area.
Screen entry, polling, repository updates and retries refresh silently. A pull
during an automatic request adopts its progress without duplicating the request;
further pulls are ignored until it completes. Leaving Home clears the indicator,
so returning does not restore an earlier pull's feedback.
Loaded content and list position remain in place; no progress
row is inserted into the list. Progress covers Questions, Plans, Challenges, profile,
status and shared-idea reads, rather than ending when Moments returns first.
Individual requests remain deduplicated. Existing stale/error messages and retry
actions handle failure, and session/relationship revocation still clears private
data. At enlarged text the header controls move below the identity to preserve
complete labels and their normal touch targets.
Manual refresh also reloads the current private [partner nickname](partner-nicknames.md).
The gesture uses Material's existing nested-scroll pull-to-refresh implementation
and themed indicator, without a new dependency or custom drag recognizer. See the
[official component guidance](https://developer.android.com/develop/ui/compose/components/pull-to-refresh).

## Notification rollout — 22 November 2026

See the [notification rollout](notifications.md#catalogue-rollout--22-november-2026) for current triggers, category controls, private tap destinations and mixed-client compatibility. Apple/APNs remains skipped.
