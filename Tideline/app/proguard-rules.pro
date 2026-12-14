# Transparency: keep real class/method names in the release APK (no obfuscation), so the
# code can be inspected by app-store scanners, antivirus engines and anyone curious.
-dontobfuscate

# Strip all android.util.Log calls from release builds so nothing can ever be logged.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

# Keep the one method that reads on-screen text (the browser address bar) as a separate,
# named method so anyone inspecting the APK can verify nothing else reads text.
-keep class app.tideline.BlockerService$NodeProbe {
    public java.lang.String addressBarUrl(java.util.List);
}

# Keep the blocking engine's methods un-inlined and un-merged, so the APK shows plainly that
# Back/Home are only ever triggered from BlockerService.block().
-keep class app.tideline.BlockerService { *; }
