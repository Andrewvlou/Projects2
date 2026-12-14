# Unscroll 1.0.0 — Privacy & Security Report

APK: `release/Unscroll-1.0.0.apk` · SHA-256 `2d021be999ad8faff1e6aca1f724ca2197dda4aa4981793d8ba9ce88757f9b82`
Scanned 2026-12-14.

## Summary

| Check | Tool | Result |
|---|---|---|
| Privacy audit of the compiled APK (permissions, APIs, trackers, accessibility powers) | androguard 4.1.4 + `tools/privacy_audit.py` | **38 / 38 passed** |
| Static security scan (source + merged manifest) | MobSF mobsfscan 1.2.0 (+ semgrep rules) | **0 errors, 0 warnings** (5 info notes, all not applicable, see below) |
| Lint: security and correctness | Android Lint (AGP 8.7.3), security checks fatal | **0 issues** |
| Compiler | Kotlin 2.0.21 with all warnings treated as errors | **clean** |
| Unit and app tests | JUnit + Robolectric (screens, service, overlay) | **30 / 30 passed** |
| Signature | apksigner | **verified** (APK Signature Scheme v2) |
| Third-party code in the APK | Gradle dependency tree | **only** `kotlin-stdlib` |

## Privacy guarantees (verified in the compiled APK)

```
  PASS  No permissions requested (found: none)
  PASS  No INTERNET permission -> app cannot send data anywhere
  PASS  Not debuggable
  PASS  Cloud/adb backup disabled (allowBackup=false)
  PASS  No cleartext traffic allowed
  PASS  Task hijacking (StrandHogg) mitigated: taskAffinity=""
  PASS  Exported launcher activity only: app.unscroll.MainActivity
  PASS  Exported service app.unscroll.BlockerService is protected by BIND_ACCESSIBILITY_SERVICE (only the OS can bind)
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
  PASS  Only the browser address-bar probe reads node text (['Lapp/unscroll/BlockerService$NodeProbe;->addressBarUrl'])
  PASS  No tracking/analytics/ads SDKs (none)
  PASS  No hard-coded http(s) endpoints in code ([])
```

## Issues found by the scans and fixed

| # | Found by | Issue | Fix |
|---|---|---|---|
| 1 | MobSF (ERROR) | Main screen open to StrandHogg 2.0 task hijacking | `taskAffinity=""`, targetSdk 35 |
| 2 | MobSF (WARNING) | minSdk 26 allowed Android 8/9, which no longer get security patches | minSdk raised to 29 (Android 10) |
| 3 | MobSF (INFO) | No tapjacking protection | `setFilterTouchesWhenObscured(true)` on the protection switch and the "Turn off" button |
| 4 | Privacy audit | R8 inlined the address-bar reader, so the APK no longer showed which code reads text | Kept `NodeProbe.addressBarUrl` as a named method; the audit now proves it is the only text read |
| 5 | Robolectric test | The "turn off" countdown relied on `CountDownTimer` | Replaced with a Handler countdown that is easy to test |
| 6 | Lint (14 warnings) | Plurals, locale number formatting, unused resources, obsolete resource folder | All fixed; Lint is now clean |
| 7 | Manual review | The installed-apps list was re-queried on every settings change | Cached in `onResume` |
| 8 | Manual review | Instagram usernames starting with "reel" (instagram.com/reelfan) would have matched | URL matching now compares whole path segments (unit-tested) |

## MobSF notes left as is (not applicable)

* **TLS pinning, certificate transparency:** the app makes no network connections at all (no INTERNET permission).
* **SafetyNet, root detection:** these protect server secrets; the app has none and stores only counts.
* **Screenshot prevention (FLAG_SECURE):** left off on purpose so you can screenshot your counter. The screen shows no sensitive data.

## Known limits (honest notes)

* Detection relies on the internal element IDs of Instagram and YouTube (e.g. `clips_viewer_view_pager`, `reel_recycler`). These apps can rename them in an update. The rules live in `Rules.kt` and are easy to update.
* In-app blocking of Facebook Reels and Snapchat Spotlight isn't possible this way: those apps don't expose stable element IDs. Their **websites** are covered, and mode 2 can block the whole app.
* Only the active (focused) window is checked. Reading other windows would need extra access, which was left out for privacy.
* Browser checks only work in the supported browsers listed in `Rules.kt`. Firefox may show only the domain in its address bar, so path-based rules (like /shorts) can miss there; whole-site rules still work.
