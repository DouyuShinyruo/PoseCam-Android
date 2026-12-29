# Project specific ProGuard / R8 rules.

# Native (JNI) methods are looked up by name; never rename or strip them.
-keepclasseswithmembernames class * {
    native <methods>;
}

# MediaPipe Tasks: JNI resolves Java classes/methods by name and signature.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.common.** { *; }
-keep class com.google.flogger.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.ai.edge.** { *; }
-dontwarn com.google.**

# Keep annotations used by MediaPipe/Guava at runtime.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
