# Smart Navigation and Phone Screen touch updates

## Step 1 — floating Back / Home controls

- Hides the normal navigation rail while a hosted app is active.
- Shows temporary Back / Home controls after touch input.
- Fades controls after 3 seconds without touch input.
- Keeps the controls at the top-right by default.
- Repositions the controls by long-pressing the dedicated `⋮` grip and dragging.
- Persists the normalized position in app-private SharedPreferences.
- Keeps drag handling separate from Back / Home click targets.

## Step 2 — Phone Screen touch streaming

Previous behavior collected the entire car-screen gesture and only replayed it after the user lifted their finger. That made a drag or map pan feel delayed and made the phone begin reacting too late.

The updated implementation:

- Starts the phone-side accessibility touch as soon as the car-screen pointer goes down.
- Streams movement to the phone in short continued accessibility gesture segments while the finger remains down.
- Sends the final release after the queued movement has been delivered.
- Preserves the existing aspect-ratio mapping and letterboxing; a touch that begins in the black letterbox is ignored, while a gesture that moves beyond the image edge is clamped to the phone-screen edge.
- Keeps the existing lock-screen guard and foreground-app detection.
- Uses Android AccessibilityService gesture injection; it does not bypass Android security or use raw input-device injection.

## Important test notes

- This changes touch forwarding, not the MediaProjection video-capture path. If the picture itself is delayed, that requires a separate measurement and may need a different optimization.
- The stream currently forwards one pointer. Multi-touch gestures such as pinch-to-zoom are not implemented by this step.
- Android AccessibilityService gesture dispatch is asynchronous. The phone and head unit must be tested together to confirm that continued strokes behave correctly on the Samsung Galaxy A52s / Android 14 setup.
- Build status: not compiled in this preparation environment because Gradle 9.8.2 and the Android SDK platform are not installed/cached here. Build in Android Studio before installing.
