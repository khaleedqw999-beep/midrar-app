# ProGuard / R8 Release Optimization Rules for Midrar
-keep class com.midrar.app.data.** { *; }
-keep class com.midrar.app.sync.** { *; }
-keep class com.midrar.app.cinema.** { *; }
-keepclassmembers class * implements java.io.Serializable { *; }
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
