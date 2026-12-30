# FrCard（手表）R8 规则
#
# 这里的数据层是手写 JsonElement 解析（Models.kt 的 Parser），没有 @Serializable 反射，
# 所以不需要整包 keep，只保留三类真的可能被反射/序列化碰到的东西。

-keepattributes Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization：即使只用 JsonElement，json 模块里也有 Serializer 查找入口
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp 在 JVM/Android 之间探测平台实现，缺类只影响可选后端
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil 2.x 按 MimeType 反射探测解码器
-dontwarn coil.**
