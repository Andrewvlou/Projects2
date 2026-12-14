# Tideline

<img src="branding/logo-512.png" width="96" align="right" alt="Tideline logo">

**Keep your apps. Stop the endless scroll.**
Tideline blocks short-form video (Instagram Reels, YouTube Shorts, TikTok…) on Android **without blocking the whole app**. It also counts every time you tried to open them.

| Home | Stats | Settings |
|---|---|---|
| <img src="release/screenshot-home.png" width="240"> | <img src="release/screenshot-stats.png" width="240"> | <img src="release/screenshot-settings.png" width="240"> |

## Features
* **Protection switch** with three **blocking modes**:
  1. *Short-form only:* blocks Reels, Shorts and short-video feeds; the rest of each app keeps working.
  2. *Short-form + apps:* also fully blocks apps you choose.
  3. *Short-form + apps + websites:* also blocks websites you choose.
* **Strict mode:** locks protection on for 1 hour, 4 hours or 1 day. Until it ends you can't turn it off, lower the mode, or unblock apps/sites. Changing the phone's clock doesn't end it early.
* **Statistics:** attempts today and all-time, a 7-day chart, and a per-platform breakdown.
* **Catches workarounds:** it detects the short-form *player screen*, however you got there (DMs, notifications, shared links, search, Explore). It also covers patched YouTube apps (ReVanced/Vanced) and TikTok-style apps, plus the short-form websites in Chrome, Samsung Internet, Firefox, Edge, Brave, Opera, DuckDuckGo and in-app browser tabs. If Back doesn't work it escalates to Home, and switching it off from system settings is reported.
* Runs in the background and survives reboots.

## Privacy
No screenshots, no screen recording, no reading of messages/posts/captions/keyboard, and it never taps inside other apps. It only receives events from the apps it guards and identifies screens by internal element IDs. **No internet permission**, so nothing can leave your phone. See [SECURITY_REPORT.md](SECURITY_REPORT.md).

## Installing (read this: Android blocks sideloaded blockers)
Every Reels/Shorts blocker needs Android's **Accessibility** permission; there is no other way to see which screen of Instagram is open. Since 2024, Google's *enhanced fraud protection* (live in many countries) **refuses outright** to install any app that uses Accessibility when the APK comes from a browser, messaging app or file manager. It checks the permission, not the app's name, logo or code, so no change to the app can get past it, and a renamed copy is blocked the same way. The two routes that work:

### Option A: install from a computer with ADB (free, ~5 minutes)
Google's check doesn't apply to ADB installs.
1. On the phone: **Settings → About phone →** tap **Build number** 7 times to unlock Developer options.
   *Xiaomi/HyperOS:* Settings → About phone → tap **OS version** 7 times.
2. **Settings → System → Developer options →** turn on **USB debugging**.
   *Xiaomi:* Settings → Additional settings → Developer options → turn on **USB debugging** *and* **Install via USB** (needs a Mi account and SIM).
3. On the computer, download Google's **SDK Platform-Tools** (developer.android.com/tools/releases/platform-tools) and unzip it.
4. Connect the phone by USB, accept the "Allow USB debugging?" prompt, then in the platform-tools folder run:
   ```
   adb install Tideline-1.0.0.apk
   ```
   (Windows: `.\adb install Tideline-1.0.0.apk`). If Play Protect shows a warning on the phone, choose **Install anyway**.
5. Turn USB debugging off again if you like. Tideline stays installed and updates install the same way.

### Option B: publish it on Google Play (permanent fix)
Apps installed from Play aren't affected. This needs a Google Play developer account (one-off fee). Play allows Accessibility for digital-wellbeing apps like this one if the app shows a clear disclosure (Tideline does) and you fill in the Accessibility declaration in Play Console. An *internal testing* track is enough for personal use.

### After installing
1. Open Tideline → turn **Protection** on → read the disclosure → **I agree**.
2. Turn on **Tideline blocker** in Accessibility settings.
   *Greyed out ("Restricted setting")?* App info → ⋮ → **Allow restricted settings**, then try again.
3. Settings tab → **Battery: allow background use** → *Unrestricted*. On Xiaomi also enable **Autostart** for Tideline.

## Build
```
./gradlew testReleaseUnitTest lintRelease assembleRelease
python3 tools/privacy_audit.py app/build/outputs/apk/release/app-release.apk   # needs: pip install androguard
```
Release signing reads `keystore.properties` (not committed).
