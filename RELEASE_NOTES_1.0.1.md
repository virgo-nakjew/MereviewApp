# Mereview 1.0.1

## Highlights

- Fixed touch-coordinate alignment for portrait-locked apps hosted on Virtual Display.
- Centered the touch input area and scaled it to match the visible portrait app viewport.
- Switched touch mapping to full-surface coordinates when hosted content changes to landscape fullscreen playback.
- Re-detects the live hosted task orientation on the next touch gesture, including when returning from fullscreen video to portrait content.

## Validation

- Virtual Display portrait app touch alignment: passed on the user's test device.
- Portrait to landscape fullscreen video touch transition: passed on the user's test device.
- Return from landscape fullscreen video to portrait touch mapping: passed on the user's test device.

## Release artifacts

Release 1.0.1 includes the Android APK, Magisk module, desktop head-unit package, and SHA256 checksums.
