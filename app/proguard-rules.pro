# Habitat Companion V3 — Slice 1 R8 Full-Mode ProGuard Rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization (Allow-list backup DTO)
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.habitat.companion.v3.core.data.backup.** { *; }
