# Safety net: disable obfuscation to avoid JNI/reflection breakage in native-heavy dependencies
# (JNA, UniFFI bindings, etc.). We still keep shrinking enabled for APK size.
-dontobfuscate
# R8 has produced VerifyErrors on some devices with aggressive optimizations enabled.
# Keep shrinking, but disable optimizations to prioritize runtime correctness.
-dontoptimize

# Keep `Companion` object fields of serializable classes.
# This avoids serializer lookup through `getDeclaredClasses` as done for named companion objects.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# Gson
-keepattributes Signature
-keep class org.fossify.commons.models.SimpleContact { *; }
-keep class org.fossify.messages.models.Attachment { *; }
-keep class org.fossify.messages.models.MessageAttachment { *; }

# Msgpack uses reflection to load MessageBufferU; keep it for release builds.
-keep class org.msgpack.core.buffer.MessageBufferU { *; }

# MediaPipe runs the AI spam filter. Its native code looks up classes and methods by name, and crashes
# the app when one is missing. Protobuf looks up message fields by name as well.
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
# Optional parts that MediaPipe refers to but does not ship.
-dontwarn com.google.auto.value.**
-dontwarn com.google.mediapipe.proto.**

# JNA (used by ldk-node-android). JNA's native layer looks up specific field/method names via JNI,
# so we must prevent obfuscation of JNA classes and members.
-keep class com.sun.jna.** { *; }
-keep class com.sun.jna.ptr.** { *; }

# ldk-node-android's UniFFI/JNA bindings also rely on reflection and native lookups for structure
# layouts and callbacks, so we must not shrink/obfuscate them.
-keep class org.lightningdevkit.ldknode.** { *; }
# Removed from the Android 37 SDK, but still used by Reprint (through Fossify Commons) on older versions.
-dontwarn android.hardware.fingerprint.FingerprintManager
-dontwarn android.hardware.fingerprint.FingerprintManager$*

-dontwarn java.awt.Component
-dontwarn java.awt.GraphicsEnvironment
-dontwarn java.awt.HeadlessException
-dontwarn java.awt.Window

-dontwarn sun.nio.ch.DirectBuffer

# WebView JS bridges rely on exact method names looked up from JavaScript.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ez-vcard's parameter registries use reflection to enumerate public constants
# and create runtime values for unknown TYPE/MEDIATYPE parameters.
-keepclassmembers,allowobfuscation class ezvcard.parameter.* extends ezvcard.parameter.VCardParameter {
    public static final <fields>;
    <init>(java.lang.String);
}

-keepclassmembers,allowobfuscation class ezvcard.parameter.* extends ezvcard.parameter.MediaTypeParameter {
    <init>(java.lang.String, java.lang.String, java.lang.String);
}
