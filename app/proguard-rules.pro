# 凯酷桌面 release 混淆/收缩规则
# 目标：弱性能车机上减小 dex 体积与启动加载；只保留运行时按名字访问的入口。

# WebView JS 桥：页面按方法名调用，必须保留注解方法
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# 无障碍 / 通知监听等清单组件由 aapt 生成规则保留类名，
# 这里额外保留其回调签名，避免收缩误删
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }

# Glide 生成模块与资源引用
-keep class * implements com.bumptech.glide.module.GlideModule { *; }
-keep class * extends com.bumptech.glide.module.AppGlideModule { *; }
-dontwarn com.bumptech.glide.**

# ADB 协议库
-keep class com.tananaev.adblib.** { *; }
-dontwarn com.tananaev.adblib.**

# 保留行号便于实车崩溃定位（不保留源码文件名）
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
