# Unscroll

<img src="branding/logo-512.png" width="96" align="right" alt="Unscroll logo">

An Android app that blocks short-form video (Instagram Reels, YouTube Shorts, TikTok…) **without blocking the whole app**, and counts how many times you tried to open it.

**Install:** copy `release/Unscroll-1.0.1.apk` to your phone (Android 10+), open it, allow "Install unknown apps".

## Modes
1. **Short-form blocker:** blocks Reels, Shorts and short-video feeds only. The rest of Instagram and YouTube keeps working. TikTok-style apps are blocked fully, since they're nothing but short-form.
2. **App blocker:** mode 1, plus fully blocks the apps you choose.
3. **App + site blocker:** mode 2, plus blocks the websites you choose in your browser.

## How it catches workarounds
It recognises the short-form **player screen itself**, not the button you tapped. Reels opened from a DM, a notification, a shared link, search, Explore or a profile are all caught. It also catches:
* Patched apps (ReVanced/Vanced YouTube) and TikTok Lite/Likee/Kwai/Snack Video/etc.
* The websites (`youtube.com/shorts`, `instagram.com/reel(s)`, `facebook.com/reel`, `snapchat.com/spotlight`, `tiktok.com`) in Chrome, Samsung Internet, Firefox, Edge, Brave, Opera, DuckDuckGo and others, including in-app Chrome tabs.
* Persistent retries: if Back doesn't get you out, it escalates to Home. (It only ever uses the system Back/Home actions; it never taps inside other apps.)
* Being switched off: turning it off takes a 10-second wait, and switching it off from system settings shows a notice in the app.

## Privacy
No screenshots, no screen recording, no reading of messages/posts/captions/keyboard. It only receives events from the apps it guards and identifies screens by internal element IDs. **No internet permission**, so nothing can leave the phone. See [SECURITY_REPORT.md](SECURITY_REPORT.md).

## First-time setup
1. Open Unscroll and turn **Protection** on. Read the disclosure and agree.
2. In Accessibility settings, turn on **Unscroll blocker**.
   *If it's greyed out ("Restricted setting"):* App info → ⋮ → **Allow restricted settings**, then try again (Android 13+ does this for apps not installed from the Play Store).
3. Recommended: **Keep running in the background** → set battery usage to Unrestricted.

## If Google Play Protect or Xiaomi's scanner blocks the install
Any app installed outside the Play Store that uses Accessibility triggers these checks, whatever its code does. In some countries Google's *enhanced fraud protection* blocks every such app installed from a browser, messaging app or file manager.
* **Play Protect "Unsafe/unrecognised app" dialog:** tap **More details → Install anyway**. You can also tap **Send app for scanning** so Google reviews it.
* **Hard block with no "Install anyway"** (enhanced fraud protection): install from a computer with `adb install Unscroll-1.0.1.apk`, which that check doesn't cover. Or have Google review the app via a Play Console developer account (the Play Protect appeals form), or publish it on Google Play.
* **Xiaomi / HyperOS "risky app" warning:** wait for the countdown and tap **Install anyway**. Or turn off Settings → Security → *Scan apps before installing*, install, then turn it back on.
* **Android 13+:** enabling the Accessibility service needs App info → ⋮ → **Allow restricted settings**.

## Build
```
./gradlew testReleaseUnitTest lintRelease assembleRelease
python3 tools/privacy_audit.py app/build/outputs/apk/release/app-release.apk   # needs: pip install androguard
```
Release signing reads `keystore.properties` (not committed).
