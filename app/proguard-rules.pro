# Jsoup optional dependency
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
# OkHttp platform classes
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Room entities are referenced reflectively by generated code only; keep names for schema stability
-keep class com.reselliq360.data.entities.** { *; }
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
