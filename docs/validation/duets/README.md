# Duets · Lovebirds

These are native Compose captures with synthetic partner data. Compare against
the approved Lovebirds study for the [Questions board](https://www.figma.com/design/LztysD1YvINX7RwZpnhhTt/Srisu?node-id=251-5423).
The current navigation shell, system safe areas and recovery controls are retained.
The six moods require the updated API. See [rollout and privacy](../../flows/sparks.md).

| Surface | Captures | Checks |
| --- | --- | --- |
| Android API 35 emulator, 1080 × 2340 at 440 dpi | [Duets](android-lovebirds.png) · [Quick pick](android-quick-pick.png) | Production composables, touch and scroll, optional guess, light and dark, native keyboard, multiline drafts, 200% font scale, search and unpaired state |
| iOS 26.5 simulator Compose runtime | [Duets](ios-lovebirds.png) · [Small dark](ios-lovebirds-small-dark.png) · [Write](ios-answer.png) · [Letters](ios-reveal.png) | 390 × 844 and 320 × 568, input through Compose semantics, skip confirmation, readability at larger scales, key recovery and restricted states |

Run the Android instrumented `QuestionsDeviceTest` on a disposable AVD and the
`SparkIosRenderTest` suite with `:composeApp:iosSimulatorArm64Test`. The Android
images capture the Compose root. The OS keyboard is checked with window insets
and is outside the captured root. The iOS captures use Skiko test surfaces.
They do not exercise the native software keyboard or an authenticated app.

The matching server suite uses an isolated test database. Live partner sessions,
remote deployment, push delivery and physical-device performance remain unverified.
