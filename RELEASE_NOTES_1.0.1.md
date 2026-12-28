# Mereview v1.0.1

## 1. Virtual Display — Touch Coordinate Fixes

- Fixed touch-coordinate alignment for portrait-locked apps hosted on Virtual Display.
- Centered the touch input area and scaled it to match the visible portrait app viewport.
- Added correct touch mapping for landscape fullscreen content.
- Re-detects the hosted task orientation on the next touch gesture.
- Supports returning from landscape fullscreen playback to portrait content.

### Device Validation
- Portrait touch alignment: PASSED.
- Portrait to landscape fullscreen transition: PASSED.
- Landscape fullscreen back to portrait: PASSED.

## 2. Multi-language UI — Work in Progress

- Added and improved language selection functionality.
- Language selection is available in the mobile interface.
- Added language selection settings for the car display interface.
- Continued UI translation work covering 15 languages.

**Completion Status: NOT 100% COMPLETE**

Some interface text and screens still require translation and refinement. The multi-language UI work remains in progress.

## 3. Audio Adjustment and Equalizer

- Audio adjustment and Equalizer functionality are working.
- The audio adjustment system has been tested and verified.

**Status: VERIFIED**

## Version Information

- Version Name: 1.0.1
- Version Code: 10101

## Release Artifacts

Release 1.0.1 includes:
- Android APK
- Magisk module
- Desktop head-unit package
- SHA256 checksums
