# Preserve app entry points and BuildConfig for R8 minification.
-keep class com.ipoledger.app.BuildConfig { *; }
-keep class com.ipoledger.app.MainActivity { *; }
-keep class com.ipoledger.app.ReminderReceiver { *; }
-keep class com.ipoledger.app.LedgerModel { *; }
-dontwarn org.robolectric.**
