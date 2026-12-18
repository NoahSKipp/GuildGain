# GuildGain ProGuard / R8 rules
-keepattributes *Annotation*
-keepclassmembers class kotlinx.serialization.** { *; }
-keep class net.openid.appauth.** { *; }
