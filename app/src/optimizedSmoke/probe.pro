-keep class com.example.VaultProbeKt { public static void verifyVault(android.content.Context); }

# AndroidJUnitRunner shares these app classes from a separately compiled APK.
# Preserve its calls only in the isolated smoke build.
-keep class androidx.tracing.Trace {
    public static void beginSection(java.lang.String);
    public static void endSection();
    public static void forceEnableAppTracing();
}
-keep class kotlin.jvm.internal.Intrinsics {
    public static boolean areEqual(java.lang.Object,java.lang.Object);
    public static void checkNotNull(java.lang.Object);
    public static void checkNotNullExpressionValue(java.lang.Object,java.lang.String);
    public static void checkNotNullParameter(java.lang.Object,java.lang.String);
}
-keep class kotlin.LazyKt** { public static kotlin.Lazy lazy(kotlin.jvm.functions.Function0); }
-keep interface kotlin.Lazy { public java.lang.Object getValue(); }
-keep interface kotlin.jvm.functions.Function0 { public java.lang.Object invoke(); }
-keep class kotlin.jvm.internal.Lambda { public <init>(int); }
