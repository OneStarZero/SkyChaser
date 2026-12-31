# 保留 TFLite Java API
-keep class org.tensorflow.lite.** { *; }
-keep class org.tensorflow.lite.nnapi.** { *; }
-dontwarn org.tensorflow.lite.**

# 保留 JNI 桥接类与 native 方法，避免 native 找不到方法
-keep class com.sky.chaser.nativebridge.NcnnBridge { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# 保留 Manifest 中声明的组件，防止被裁剪/改名
-keep class com.sky.chaser.SkyApp { *; }
-keep class com.sky.chaser.ui.MainActivity { *; }
-keep class com.sky.chaser.ui.SettingsActivity { *; }
-keep class com.sky.chaser.service.SkyChaserService { *; }
-keep class com.sky.chaser.gesture.SkyAccessibilityService { *; }

# 保留必要属性
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# 不打印无关警告
-dontwarn java.lang.invoke.**
-dontwarn org.jetbrains.annotations.**
-keep class com.sky.chaser.nativebridge.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class org.tensorflow.lite.** { *; }