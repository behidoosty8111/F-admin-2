# F ADMIN Release R8 / ProGuard Configuration

# Preserve stack trace metadata cleanly while obfuscating release binaries
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Entry points declared in AndroidManifest.xml
-keep class com.example.FAdminApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.notifications.ReminderAlarmReceiver { *; }
-keep class com.example.notifications.ReminderRescheduleReceiver { *; }

# Navigation Compose type-safe routes & kotlinx.serialization payloads
-keep,includedescriptorclasses class com.example.ui.navigation.** { *; }
-keep,includedescriptorclasses class com.example.domain.contentimport.** { *; }
-keep,includedescriptorclasses class com.example.domain.assessment.** { *; }
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.example.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }

# Room database, DAOs, and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.example.data.local.db.entity.** { *; }
-keep @androidx.room.Dao interface com.example.data.local.db.dao.** { *; }
-keep class com.example.data.local.db.FAdminDatabase { *; }
-keep class com.example.data.local.db.FAdminDatabase_Impl { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
