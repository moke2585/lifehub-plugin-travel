# 旅迹 APK 的 R8 规则。
# 插件通过 provider 返回 JSON，主要依赖 kotlinx.serialization 的编译期序列化器；
# 保留序列化相关的注解与生成的 serializer，避免收缩后反序列化失败。

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# kotlinx.serialization：保留 @Serializable 生成的 $serializer 与 Companion.serializer()
-keep,includedescriptorclasses class com.lifehub.app.plugins.**$$serializer { *; }
-keepclassmembers class com.lifehub.app.plugins.** {
    *** Companion;
}
-keepclasseswithmembers class com.lifehub.app.plugins.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.lifehub.pluginapi.**$$serializer { *; }
-keepclassmembers class com.lifehub.pluginapi.** {
    *** Companion;
}
-keepclasseswithmembers class com.lifehub.pluginapi.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.lifehub.app.plugin.runtime.**$$serializer { *; }
-keepclassmembers class com.lifehub.app.plugin.runtime.** {
    *** Companion;
}
-keepclasseswithmembers class com.lifehub.app.plugin.runtime.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 保留 Provider 与 FileProvider 引用的入口类（Manifest 已保留，显式声明便于排查）。
-keep class com.lifehub.plugin.travel.apk.TravelApkProvider { *; }
-keep class androidx.core.content.FileProvider { *; }
