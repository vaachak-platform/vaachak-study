# Device support

Proposed Android 11/API 30 minimum; validate actual device compatibility before committing to PDF engine. Target current supported SDK at implementation time. No iOS or desktop shipping commitment.

Compact phone: bottom navigation, single-pane reader/lesson, accessible settings. Compact E Ink: high contrast, static page controls, no default animation, physical page keys where supported. Large E Ink/tablet: adaptive window-size rail and optional reader/note or Tutor/source split pane. Handle rotation, window resizing, font scaling, keyboard/stylus and screen readers. Use semantic patterns/labels in monochrome; never rely solely on color.

Manual E Ink mode, batched AI responses, low-refresh exam timer, page movement without unnecessary animation. Optional vendor-specific adapters must have generic fallback. No assumption all readers support refresh APIs, stylus, microphone or installed TTS voices.

Test API 30 and a current API emulator; modern physical phone, compact E Ink, large E Ink/tablet where available. Test exact signed APK on physical phone and E Ink before production; unavailable hardware is explicitly deferred, not reported as passed. Record OS/device, build hash, scenarios and failures.

## v1.0.0 actual supported scope

Manifest minimum API 30, target 36. Signed runtime accepted on API35 phone/E Ink AVDs; targeted engineering compatibility on API30/34/35/36 is narrower than exhaustive signed testing. PDF text extraction/search API35+. Physical Samsung/BOOX, stylus, refresh, battery and complete manual accessibility are deferred, not qualified. See [release record](../RELEASE_V1.0.0.md). Earlier proposed device targets above are not certification.
