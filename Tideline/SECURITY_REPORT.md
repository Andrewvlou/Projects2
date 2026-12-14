# Tideline 1.0.0: Privacy & Security Report

APK: `release/Tideline-1.0.0.apk` · package `app.tideline` · SHA-256 `5e13a47ce6ea09aca252d9f02d3cc5ad4250a1e2a58b8961a43ccd4726c25579`
Scanned 2026-12-14.

## Summary

| Check | Tool | Result |
|---|---|---|
| Privacy audit of the compiled APK (permissions, APIs, trackers, accessibility powers, behaviour) | androguard 4.1.4 + `tools/privacy_audit.py` | **42 / 42 passed** |
| Static security scan (source + merged manifest) | MobSF mobsfscan 1.2.0 (+ semgrep rules) | **0 errors, 0 warnings** (5 info notes, not applicable, see below) |
| Lint: security and correctness | Android Lint (AGP 8.7.3), security checks fatal | **0 issues** |
| Compiler | Kotlin 2.0.21, all warnings treated as errors | **clean** |
| Tests | JUnit + Robolectric (screens, tabs, strict mode, service, overlay) | **35 / 35 passed** |
| Signature | apksigner | **verified**, v1 + v2 + v3 |
| Third-party code in the APK | Gradle dependency tree | **only** `kotlin-stdlib` |

## What the compiled APK can and cannot do (verified)

```
  PASS  No permissions requested (found: none)
  PASS  No INTERNET permission -> app cannot send data anywhere
  PASS  Not debuggable
  PASS  Cloud/adb backup disabled (allowBackup=false)
  PASS  No cleartext traffic allowed
  PASS  Task hijacking (StrandHogg) mitigated: taskAffinity=""
  PASS  Exported launcher activity only: app.tideline.MainActivity
  PASS  Exported service app.tideline.BlockerService is protected by BIND_ACCESSIBILITY_SERVICE (only the OS can bind)
  PASS  No content providers or broadcast receivers
  PASS  Accessibility config found
  PASS  Accessibility: canTakeScreenshot NOT granted
  PASS  Accessibility: canRequestFilterKeyEvents NOT granted
  PASS  Accessibility: canPerformGestures NOT granted
  PASS  Accessibility: canRequestTouchExplorationMode NOT granted
  PASS  Accessibility: canRequestFingerprintGestures NOT granted
  PASS  Accessibility: canControlMagnification NOT granted
  PASS  Accessibility: keystrokes are NOT filtered/read
  PASS  Accessibility: does NOT read other windows (only the active app)
  PASS  Accessibility: uses element IDs (flagReportViewIds) to recognise screens
  PASS  Never uses network sockets/URLs
  PASS  Never uses TLS sockets
  PASS  Never uses HTTP libraries
  PASS  Never uses WebView
  PASS  Never uses screen recording (MediaProjection)
  PASS  Never uses screen pixel capture
  PASS  Never uses clipboard
  PASS  Never uses location
  PASS  Never uses phone state
  PASS  Never uses accounts
  PASS  Never uses camera/microphone
  PASS  Never uses dynamic code loading
  PASS  Never uses shell commands
  PASS  Never uses logging
  PASS  Never uses writing files
  PASS  Never calls AccessibilityService.takeScreenshot
  PASS  Only the browser address-bar probe reads node text (['Lapp/tideline/BlockerService$NodeProbe;->addressBarUrl'])
  PASS  Never taps/types/scrolls inside other apps (only Back/Home)
  PASS  Back/Home actions only come from the blocking service
  PASS  Code is not obfuscated (readable class names, e.g. ['Lapp/tideline/Action;', 'Lapp/tideline/AppPickerActivity$$ExternalSyntheticLambda1;', 'Lapp/tideline/AppPickerActivity$$ExternalSyntheticLambda2;'])
  PASS  Signed with APK signature schemes v1 + v2 + v3
  PASS  No tracking/analytics/ads SDKs (none)
  PASS  No hard-coded http(s) endpoints in code ([])

42 passed, 0 failed
```

## Design choices that keep it from looking like malware
Sideloaded apps that use Accessibility are judged on whether they behave like banking trojans, which also use Accessibility. Tideline avoids every such pattern it doesn't need:

* **Never acts inside other apps:** no taps, typing, scrolling or gestures. Only the system Back / Home actions.
* **No touch-capturing overlays:** the "blocked" notice is a small banner that can't be touched (`FLAG_NOT_TOUCHABLE`); touches pass through.
* **Readable code:** R8 obfuscation is off, so any scanner or reviewer can read what each class does.
* **No network, no permissions, no trackers, no dynamic code loading, no logging, no files written.**
* Signed with all three APK signature schemes; no git commit ID embedded in the APK.

## Fixed during development

| Found by | Issue | Fix |
|---|---|---|
| MobSF (ERROR) | Main screen open to StrandHogg 2.0 task hijacking | `taskAffinity=""`, targetSdk 35 |
| MobSF (WARNING) | minSdk allowed Android 8/9, which no longer get security patches | minSdk 29 (Android 10) |
| MobSF (INFO) | No tapjacking protection | `setFilterTouchesWhenObscured(true)` on the protection switch and "Turn off" button |
| Privacy audit | R8 optimisation hid which code reads text / triggers Back & Home | Kept those methods named; the audit now proves where each happens |
| Lint | Plurals, locale number formatting, unused resources, a layout with too many views | All fixed (layout split into one file per tab) |
| Screenshot review | Stats bars sized before the screen was measured (rendered as dots) | Weight-based bars |
| Manual review | instagram.com/reelfan-style usernames would have matched as Reels | Whole path-segment URL matching (unit-tested) |

## MobSF notes left as is (not applicable)
* **TLS pinning, certificate transparency:** the app makes no network connections at all.
* **SafetyNet, root detection:** these protect server secrets; the app has none.
* **Screenshot prevention:** left off on purpose so you can share your stats. No sensitive data is shown.

## Install-time scanners (Google Play Protect, Xiaomi)
These can't be run outside a phone, so they weren't tested here. Google's *enhanced fraud protection* blocks **any** app that uses Accessibility when it's sideloaded from a browser, messaging app or file manager, whatever its code. Install with ADB or via Google Play instead (see README).

## Known limits
* Detection relies on Instagram's and YouTube's internal element IDs (e.g. `clips_viewer_view_pager`, `reel_recycler`), which an app update can rename. The rules live in `Rules.kt`.
* Facebook Reels and Snapchat Spotlight *inside their apps* aren't detectable this way (no stable IDs); their websites are covered, and the apps can be blocked fully.
* Only the active window is checked, and browser checks only work in the supported browsers.
