# ==========================================================================
# gms-MLkit R8 / ProGuard rules
#
# This app loads code REFLECTIVELY by name: Chimera resolves module
# InstanceProvider / proxy Activity classes from config strings, the registries
# reference component class names as literals, and Wire proto messages are
# accessed through generated adapters. R8 must therefore NOT rename or strip the
# project's own classes/members. We keep the whole app surface and let R8 shrink
# only the library dependencies (kotlinx, AndroidX).
# ==========================================================================

# --- Reflection metadata required across the board ---
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions

# --- Chimera kernel: proxies + InstanceProvider loaded by class name ---
-keep class com.google.android.chimera.** { *; }
-keep class com.google.android.gms.** { *; }

# --- Project code: registries reference component class names as strings ---
-keep class org.chimera.** { *; }

# --- Wire / protobuf runtime ---
-keep class com.squareup.wire.** { *; }
-keepclassmembers class * extends com.squareup.wire.Message { *; }
-keepclassmembers class * extends com.squareup.wire.Message$Builder { *; }
-keep,allowobfuscation @interface com.squareup.wire.WireField

# --- Kotlin metadata (reflection / coroutines) ---
-keep class kotlin.Metadata { *; }
-dontwarn org.jetbrains.annotations.**
