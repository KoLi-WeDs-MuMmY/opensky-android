# ProGuard rules for Opensky Android
-keep class com.opensky.android.accessibility.OpenskyAccessibilityService { *; }
-keep class com.opensky.android.ai.** { *; }
-keep class com.opensky.android.command.** { *; }
-keep class com.opensky.android.voice.** { *; }
-keep class com.opensky.android.settings.** { *; }

-dontwarn org.json.**
-dontwarn okhttp3.**
-dontwarn androidx.datastore.**
