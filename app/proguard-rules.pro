# kotlinx.serialization: @Serializable 모델과 생성된 serializer 유지
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.hongbong.smartcam.ai.**$$serializer { *; }
-keepclassmembers class com.hongbong.smartcam.ai.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.hongbong.smartcam.ai.SceneAdvice { *; }
-keep class com.hongbong.smartcam.ai.PosePoint { *; }
-keep class com.hongbong.smartcam.ai.ColorAdvice { *; }

# OkHttp (선택 의존성 경고 무시)
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
