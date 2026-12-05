
# Preserve annotations and generic signatures
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# Preserve native method names for JNI
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Preserve Java native method declarations
-keepclassmembers class * {
    native <methods>;
}

# Preserve enum methods
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve custom Parcelable creators
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}

# Keep Kotlin metadata annotation
-keep class kotlin.Metadata {
    *;
}

# ==========================================
# OkHttp - Optional TLS Providers
# ==========================================

-dontwarn org.bouncycastle.jsse.**
-dontwarn org.bouncycastle.jce.**

-dontwarn org.conscrypt.**

-dontwarn org.openjsse.**

# ==========================================
# Preserve JNI methods
# ==========================================

-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ==========================================
# Preserve annotations
# ==========================================

-keepattributes *Annotation*
-keepattributes Signature
-keepattributes InnerClasses
-keepattributes EnclosingMethod
