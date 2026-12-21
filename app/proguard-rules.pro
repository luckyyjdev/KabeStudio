# Keep JNI methods and callbacks invoked from native C++ (upscaler_jni.cpp)
-keep class com.bgstudio.app.upscale.AnimeUpscaler {
    native <methods>;
}
-keep interface com.bgstudio.app.upscale.UpscaleProgressListener {
    *;
}
-keep class * implements com.bgstudio.app.upscale.UpscaleProgressListener {
    *;
}

# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.bgstudio.app.domain.**$$serializer { *; }
-keepclassmembers class com.bgstudio.app.domain.** {
    *** Companion;
}
-keepclasseswithmembers class com.bgstudio.app.domain.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.bgstudio.app.data.HistoryEntry$$serializer { *; }
-keepclassmembers class com.bgstudio.app.data.HistoryEntry {
    *** Companion;
}
-keepclasseswithmembers class com.bgstudio.app.data.HistoryEntry {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.bgstudio.app.data.GitHubReleaseDto$$serializer { *; }
-keep,includedescriptorclasses class com.bgstudio.app.data.GitHubAssetDto$$serializer { *; }
-keepclassmembers class com.bgstudio.app.data.GitHub* {
    *** Companion;
}
-keepclasseswithmembers class com.bgstudio.app.data.GitHub* {
    kotlinx.serialization.KSerializer serializer(...);
}
