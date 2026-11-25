# Meta Wearables DAT a MockDeviceKit: ponechat celé (reflexe, IPC, experimentální API).
-keep class com.meta.wearable.** { *; }
-dontwarn com.meta.wearable.**
# ML Kit má vlastní consumer pravidla; jistota pro nativní knihovnu.
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class cz.druheoci.** { *; }
