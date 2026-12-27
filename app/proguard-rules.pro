-keep class com.sky.chaser.nativebridge.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keepattributes Signature,*Annotation*

-keep class com.sky.chaser.nativebridge.NcnnBridge { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
