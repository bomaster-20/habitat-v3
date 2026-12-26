# Habitat Companion V3 — Slice 6 RC1 R8 Full-Mode ProGuard Rules (ADR-0004)
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# kotlinx.serialization (Allow-list backup DTO, UI config, Extensions, Dungeon graph)
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.habitat.companion.v3.core.data.backup.** { *; }
-keep class com.habitat.companion.v3.core.data.ui.** { *; }
-keep class com.habitat.companion.v3.core.data.hub.** { *; }
-keep class com.habitat.companion.v3.core.data.rpg.** { *; }
-keep class com.habitat.companion.v3.core.domain.ui.** { *; }
-keep class com.habitat.companion.v3.core.domain.hub.** { *; }
-keep class com.habitat.companion.v3.core.domain.rpg.** { *; }
-keep class com.habitat.companion.v3.core.domain.synergy.** { *; }
-keep class com.habitat.companion.v3.core.domain.ai.** { *; }
-keep class com.habitat.companion.v3.core.domain.anki.** { *; }
-keep class com.habitat.companion.v3.core.domain.calendar.** { *; }
-keep class com.habitat.companion.v3.core.domain.curbox.** { *; }
-keep class com.habitat.companion.v3.core.domain.finance.** { *; }
-keep class com.habitat.companion.v3.core.domain.health.** { *; }
-keep class com.habitat.companion.v3.core.domain.tasks.** { *; }
-keep class com.habitat.companion.v3.core.domain.fitness.** { *; }

# Room 2.7.1 generated database & entities
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class *
-keep class com.habitat.companion.v3.core.data.db.** { *; }

# Curbox AIDL v7 IPC contract
-keep interface neth.iecal.curbox.api.** { *; }
-keep class neth.iecal.curbox.api.** { *; }

# Health Connect 1.1.0 rationale activity & client reflection
-keep class com.habitat.companion.v3.integration.healthconnect.HealthConnectRationaleActivity { *; }
-keep class androidx.health.connect.** { *; }
-dontwarn androidx.health.connect.client.impl.platform.**

# Finance Alert NotificationListenerService
-keep class com.habitat.companion.v3.integration.financealerts.FinanceAlertNotificationListenerService { *; }

# AndroidKeyStore & JCA crypto providers
-keep class com.habitat.companion.v3.core.data.security.** { *; }
-keep class com.habitat.companion.v3.core.data.sync.** { *; }
-keep class com.habitat.companion.v3.core.domain.sync.** { *; }

# ZXing pure-Java QR encoder
-keep class com.google.zxing.qrcode.** { *; }
-keep class com.google.zxing.common.** { *; }
-dontwarn com.google.zxing.**

# Avoid warnings for optional compile-only annotations
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn kotlinx.serialization.**
