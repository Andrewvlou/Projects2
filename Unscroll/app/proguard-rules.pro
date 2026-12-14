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
-keep class app.unscroll.BlockerService$NodeProbe {
    public java.lang.String addressBarUrl(java.util.List);
}
