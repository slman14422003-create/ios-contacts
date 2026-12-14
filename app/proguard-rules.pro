-keepattributes *Annotation*
-dontwarn kotlin.**
-keep class eightbitlab.com.blurview.** { *; }

-keep class com.iosphone.app.telecom.** { *; }
-keep class com.iosphone.app.ContactsApp { *; }
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-dontwarn org.jetbrains.annotations.**

# Release builds print nothing but errors to logcat.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}
