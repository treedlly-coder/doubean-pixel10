# Add project specific ProGuard rules here.
# Preserve line numbers for readable stack traces
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,InnerClasses,Signature

# Kotlinx Serialization polymorphic DTOs, AuthSession, and Navigation 3 @Serializable NavKeys
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep,includedescriptorclasses class com.github.bumblebee202111.doubean.core.network.model.**$$serializer { *; }
-keepclassmembers class com.github.bumblebee202111.doubean.core.network.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.github.bumblebee202111.doubean.core.network.api.**$$serializer { *; }
-keepclassmembers class com.github.bumblebee202111.doubean.core.network.api.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.github.bumblebee202111.doubean.model.**$$serializer { *; }
-keepclassmembers class com.github.bumblebee202111.doubean.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.github.bumblebee202111.doubean.navigation.**$$serializer { *; }
-keep,includedescriptorclasses class com.github.bumblebee202111.doubean.feature.**NavKey** { *; }

# Keep optional logging / reflection warnings quiet
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-dontwarn kotlinx.serialization.**