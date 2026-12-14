#!/usr/bin/env python3
"""
Privacy & security audit of the built Tideline APK (uses androguard).

Fails (exit 1) if the compiled app could:
  * reach the network, or holds any dangerous / screen-capture permission
  * take screenshots, record the screen, read keystrokes or the clipboard
  * contain an analytics / ads / crash-reporting SDK
  * expose unprotected components, be debuggable or be backed up to the cloud
  * read on-screen text anywhere other than the browser address-bar check
  * tap, type, scroll or gesture inside other apps (only system Back / Home)
  * hide its code (obfuscation) or be incompletely signed

Usage: python3 tools/privacy_audit.py app/build/outputs/apk/release/app-release.apk
"""
import re
import sys
from androguard.misc import AnalyzeAPK
from androguard.core.axml import AXMLPrinter
from loguru import logger

logger.remove()  # androguard is chatty

NS = "{http://schemas.android.com/apk/res/android}"
apk_path = sys.argv[1]
a, dexes, dx = AnalyzeAPK(apk_path)
fails, passes = [], []


def check(ok, msg):
    (passes if ok else fails).append(msg)


# 1. Permissions ---------------------------------------------------------------------------
perms = sorted(a.get_permissions())
check(perms == [], f"No permissions requested (found: {perms or 'none'})")
check("android.permission.INTERNET" not in perms, "No INTERNET permission -> app cannot send data anywhere")

# 2. Manifest hardening -------------------------------------------------------------------
manifest = a.get_android_manifest_xml()
app_el = manifest.find("application")
attr = lambda el, n: el.get(NS + n)
check(attr(app_el, "debuggable") in (None, "false"), "Not debuggable")
check(attr(app_el, "allowBackup") == "false", "Cloud/adb backup disabled (allowBackup=false)")
check(attr(app_el, "usesCleartextTraffic") != "true", "No cleartext traffic allowed")
check(attr(app_el, "taskAffinity") == "", "Task hijacking (StrandHogg) mitigated: taskAffinity=\"\"")

exported = []
for tag in ("activity", "activity-alias", "service", "receiver", "provider"):
    for el in app_el.findall(tag):
        if attr(el, "exported") == "true" or (attr(el, "exported") is None and el.find("intent-filter") is not None):
            exported.append((tag, attr(el, "name"), attr(el, "permission")))
for tag, name, perm in exported:
    if tag == "activity" and name.endswith(".MainActivity"):
        check(True, f"Exported launcher activity only: {name}")
    elif tag == "service":
        check(perm == "android.permission.BIND_ACCESSIBILITY_SERVICE",
              f"Exported service {name} is protected by BIND_ACCESSIBILITY_SERVICE (only the OS can bind)")
    else:
        check(False, f"Unexpected exported component: {tag} {name}")
check(not app_el.findall("provider") and not app_el.findall("receiver"), "No content providers or broadcast receivers")

# 3. Accessibility service capabilities ---------------------------------------------------
acc = None
for f in a.get_files():
    if f.startswith("res/") and f.endswith(".xml"):
        try:
            xml = AXMLPrinter(a.get_file(f)).get_xml_obj()
        except Exception:
            continue
        if xml is not None and xml.tag == "accessibility-service":
            acc = xml
check(acc is not None, "Accessibility config found")
if acc is not None:
    flags = (attr(acc, "accessibilityFlags") or "0")
    flags = int(flags, 16) if flags.startswith("0x") else int(flags)
    for name in ("canTakeScreenshot", "canRequestFilterKeyEvents", "canPerformGestures",
                 "canRequestTouchExplorationMode", "canRequestFingerprintGestures",
                 "canControlMagnification"):
        check(attr(acc, name) in (None, "false"), f"Accessibility: {name} NOT granted")
    # FLAG_REQUEST_FILTER_KEY_EVENTS=0x20, FLAG_RETRIEVE_INTERACTIVE_WINDOWS=0x40, FLAG_INCLUDE_NOT_IMPORTANT_VIEWS=0x2
    check(not flags & 0x20, "Accessibility: keystrokes are NOT filtered/read")
    check(not flags & 0x40, "Accessibility: does NOT read other windows (only the active app)")
    check(flags & 0x10, "Accessibility: uses element IDs (flagReportViewIds) to recognise screens")

# 4. Code: APIs the app must never call ---------------------------------------------------
forbidden = {
    r"^Ljava/net/(Socket|URL|HttpURLConnection|DatagramSocket|ServerSocket)": "network sockets/URLs",
    r"^Ljavax/net/": "TLS sockets",
    r"^Lokhttp3/|^Lretrofit2/|^Lcom/android/volley/": "HTTP libraries",
    r"^Landroid/webkit/WebView;": "WebView",
    r"^Landroid/media/projection/": "screen recording (MediaProjection)",
    r"^Landroid/view/PixelCopy;|^Landroid/media/ImageReader;": "screen pixel capture",
    r"^Landroid/content/ClipboardManager;": "clipboard",
    r"^Landroid/location/": "location",
    r"^Landroid/telephony/": "phone state",
    r"^Landroid/accounts/": "accounts",
    r"^Landroid/hardware/camera|^Landroid/media/MediaRecorder;|^Landroid/media/AudioRecord;": "camera/microphone",
    r"^Ldalvik/system/(DexClassLoader|PathClassLoader|InMemoryDexClassLoader);": "dynamic code loading",
    r"^Ljava/lang/(Runtime|ProcessBuilder);": "shell commands",
    r"^Landroid/util/Log;": "logging",
    r"^Ljava/io/FileOutputStream;": "writing files",
}
external_called = set()
for m in dx.get_methods():
    if m.is_external():
        continue
    for _, callee, _ in m.get_xref_to():
        external_called.add((callee.class_name, callee.name, m.class_name, m.name))
for pat, what in forbidden.items():
    hits = sorted({f"{c}->{n} (in {fc}{fn})" for c, n, fc, fn in external_called if re.search(pat, c)})
    check(not hits, f"Never uses {what}" + (f": {hits[:3]}" if hits else ""))

# Screenshot API of AccessibilityService.
shots = [x for x in external_called if x[1] in ("takeScreenshot", "takeScreenshotOfWindow")]
check(not shots, "Never calls AccessibilityService.takeScreenshot")

# Text reading: AccessibilityNodeInfo.getText may only be used by the address-bar probe.
text_reads = sorted({f"{fc}->{fn}" for c, n, fc, fn in external_called
                     if c == "Landroid/view/accessibility/AccessibilityNodeInfo;" and n in ("getText", "getContentDescription", "getHintText", "getStateDescription")})
check(len(text_reads) <= 1 and all("NodeProbe" in t or "addressBar" in t for t in text_reads),
      f"Only the browser address-bar probe reads node text ({text_reads})")

# Never acts *inside* another app: no taps, typing, scrolling or gestures. Only the
# system-wide Back / Home actions (performGlobalAction) are allowed.
acting = sorted({f"{fc}->{fn}" for c, n, fc, fn in external_called
                 if (c == "Landroid/view/accessibility/AccessibilityNodeInfo;" and n == "performAction")
                 or n == "dispatchGesture"})
check(not acting, f"Never taps/types/scrolls inside other apps ({acting or 'only Back/Home'})")
globals_used = sorted({fc for c, n, fc, fn in external_called if n == "performGlobalAction"})
check(all("BlockerService" in g for g in globals_used), "Back/Home actions only come from the blocking service")

# 5. Transparency: readable code, fully signed ---------------------------------------------
app_classes = [c.name for c in dx.get_classes() if c.name.startswith("Lapp/tideline/") and not c.is_external()]
short = [c for c in app_classes if re.fullmatch(r"Lapp/tideline/[a-z]{1,2};", c)]
check(app_classes and not short, f"Code is not obfuscated (readable class names, e.g. {sorted(app_classes)[:3]})")
check(a.is_signed_v1() and a.is_signed_v2() and a.is_signed_v3(), "Signed with APK signature schemes v1 + v2 + v3")

# 6. Trackers / ads / analytics SDKs ------------------------------------------------------
trackers = ("Lcom/google/firebase", "Lcom/google/android/gms", "Lcom/crashlytics", "Lio/sentry", "Lcom/facebook",
            "Lcom/appsflyer", "Lcom/adjust", "Lcom/mixpanel", "Lcom/amplitude", "Lcom/flurry", "Lcom/onesignal",
            "Lcom/google/ads", "Lcom/unity3d/ads", "Lcom/applovin", "Lcom/segment", "Lcom/bugsnag")
classes = {c.name for c in dx.get_classes()}
found = sorted({t for t in trackers if any(c.startswith(t) for c in classes)})
check(not found, f"No tracking/analytics/ads SDKs ({found or 'none'})")

# 7. Hard-coded endpoints ------------------------------------------------------------------
urls = sorted({s for d in dexes for s in d.get_strings() if re.search(r"https?://", str(s))
               and "schemas.android.com" not in str(s)})
check(not urls, f"No hard-coded http(s) endpoints in code ({urls[:5]})")

# Report ------------------------------------------------------------------------------------
print(f"Privacy audit of {apk_path}\n")
for p in passes:
    print("  PASS ", p)
for f in fails:
    print("  FAIL ", f)
print(f"\n{len(passes)} passed, {len(fails)} failed")
sys.exit(1 if fails else 0)
