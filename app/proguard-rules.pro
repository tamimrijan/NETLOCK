# NETLOCK R8 rules.
# The app uses no reflection-based serialization; framework entry points (Activity,
# Service, Receivers) are kept automatically via the merged manifest.

# Strip verbose/debug logging from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep line numbers for readable crash traces, hide original file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
