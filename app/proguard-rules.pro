# TDLib is called from native code and through reflection-like JNI lookups: keep it whole.
-keep class org.drinkless.tdlib.** { *; }
-keepclassmembers class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

# Our own data source is created by name from nothing special, but keep it simple and safe.
-keep class com.siyam.tgapp.TdDataSource { *; }
-keep class com.siyam.tgapp.TdDataSource$Factory { *; }

-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn org.conscrypt.**
