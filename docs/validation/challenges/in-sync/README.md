# Challenges verification

See the [flow and original references](../../../flows/challenges.md). Both local
branches were codex/duets-lovebirds, starting at frontend 6083d410 and backend
9453e8c. The captures use synthetic state in production Compose content.

| Screen | Android | iOS |
| --- | --- | --- |
| Lucky dip | [Discovery](android-catalogue.png) | [Discovery](ios-catalogue.png) |
| Lucky dip during draw | [Capsules and dial](android-drawing.png) | [Capsules and dial](ios-drawing.png) |
| In sync | [Song, small dark](android-song-dark.png), [portrait](android-portrait.png) | [Song](ios-song.png) |
| Our trail | [History](android-history.png) | [History](ios-history.png) |

The animation follow-up ran the scoped Challenges suites on Android
(Robolectric) and the iPhone 17 Pro simulator. Both reported 35 tests
with zero failures. The iOS live test still had no fixture. The captures above
use a controlled clock. The Android interaction test also checks rapid taps.

Earlier feature verification

- Android debug unit tests, including native-graphics Robolectric renders, ran
  831 tests with 8 skipped and no failures. The Android 35 emulator passed both
  ChallengesDeviceTest cases using a synthetic send callback. They cover IME
  visibility, explicit sending, portrait gestures, undo and PNG encoding.
- iPhone 17 Pro simulator, iOS 26.5, ran the challenges package through
  iosSimulatorArm64Test. 32 checks exercised state, rendering, filtering,
  redraw, invite, history, song navigation and PNG encoding. The additional
  opt-in live test returned immediately because its fixture was absent.
- Theme audit and Django checks passed. No migration drift. The isolated
  SQLite run passed with 51 skips out of 555. All 555 tests passed using
  the disposable PostgreSQL 17 cluster.
- The device tests do not establish live delivery or receipt by a second user.
  The iOS simulator checks use Compose test input and do not cover the native
  software keyboard. No real photos, private conversations or live accounts were used.
