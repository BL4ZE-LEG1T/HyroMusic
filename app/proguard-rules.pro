# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# WEB_REMIX Streaming - WebView JavaScript interfaces
-keepclassmembers class hyro.music.bish4l.utils.sabr.EjsNTransformSolver$SolverWebView {
    @android.webkit.JavascriptInterface public *;
}
-keepclassmembers class hyro.music.bish4l.utils.cipher.CipherWebView {
    @android.webkit.JavascriptInterface public *;
}
-keepclassmembers class hyro.music.bish4l.utils.potoken.PoTokenWebView {
    @android.webkit.JavascriptInterface public *;
}

# Keep streaming utility classes
-keep class hyro.music.bish4l.utils.cipher.** { *; }
-keep class hyro.music.bish4l.utils.sabr.** { *; }
-keep class hyro.music.bish4l.utils.potoken.** { *; }

# Keep coroutine continuation for WebView callbacks
-keepclassmembers class * {
    void resume(...);
    void resumeWithException(...);
}

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
-renamesourcefileattribute SourceFile

## Kotlin Serialization
# Keep `Companion` object fields of serializable classes.
# This avoids serializer lookup through `getDeclaredClasses` as done for named companion objects.
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclasseswithmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclasseswithmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @Polymorphic are used at runtime for polymorphic serialization.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-dontwarn javax.servlet.ServletContainerInitializer
-dontwarn org.bouncycastle.jsse.BCSSLParameters
-dontwarn org.bouncycastle.jsse.BCSSLSocket
-dontwarn org.bouncycastle.jsse.provider.BouncyCastleJsseProvider
-dontwarn org.conscrypt.Conscrypt$Version
-dontwarn org.conscrypt.Conscrypt
-dontwarn org.conscrypt.ConscryptHostnameVerifier
-dontwarn org.openjsse.javax.net.ssl.SSLParameters
-dontwarn org.openjsse.javax.net.ssl.SSLSocket
-dontwarn org.openjsse.net.ssl.OpenJSSE
-dontwarn org.slf4j.impl.StaticLoggerBinder

## Rules for NewPipeExtractor
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.javascript.engine.** { *; }
-dontwarn org.mozilla.javascript.JavaToJSONConverters
-dontwarn org.mozilla.javascript.tools.**
-keep class javax.script.** { *; }
-dontwarn javax.script.**
-keep class jdk.dynalink.** { *; }
-dontwarn jdk.dynalink.**

## Logging (does not affect Timber)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    ## Leave in release builds
    #public static int i(...);
    #public static int w(...);
    #public static int e(...);
}

# Generated automatically by the Android Gradle plugin.
-dontwarn java.beans.BeanDescriptor
-dontwarn java.beans.BeanInfo
-dontwarn java.beans.IntrospectionException
-dontwarn java.beans.Introspector
-dontwarn java.beans.PropertyDescriptor

# Keep all classes within the kuromoji package
-keep class com.atilika.kuromoji.** { *; }

## Queue Persistence Rules
# Keep queue-related classes to prevent serialization issues in release builds
-keep class hyro.music.bish4l.models.PersistQueue { *; }
-keep class hyro.music.bish4l.models.PersistPlayerState { *; }
-keep class hyro.music.bish4l.models.QueueData { *; }
-keep class hyro.music.bish4l.models.QueueType { *; }
-keep class hyro.music.bish4l.playback.queues.** { *; }

# Keep serialization methods for queue persistence
-keepclassmembers class * implements java.io.Serializable {
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
}

## UCrop Rules
-dontwarn com.yalantis.ucrop**
-keep class com.yalantis.ucrop** { *; }
-keep interface com.yalantis.ucrop** { *; }

## Google Cast Rules
-keep class hyro.music.bish4l.cast.** { *; }
-keep class com.google.android.gms.cast.** { *; }
-keep class androidx.mediarouter.** { *; }

## JSoup re2j optional dependency
-dontwarn com.google.re2j.**

# Vibra fingerprint library
-keep class hyro.music.bish4l.recognition.VibraSignature { *; }
-keepclassmembers class hyro.music.bish4l.recognition.VibraSignature {
    native <methods>;
}

## Kotlin Reflection Fix
-keep class kotlin.Metadata { *; }
-keep class kotlin.reflect.** { *; }
-dontwarn kotlin.reflect.**

## Ktor Serialization
-keep class io.ktor.** { *; }
-keepclassmembers class io.ktor.** { *; }
-dontwarn io.ktor.**

## Shazam Models
-keep class com.music.shazamkit.models.** { *; }
-keepclassmembers class com.music.shazamkit.models.** {
    *;
}

## Kotlinx Serialization
-keepattributes *Annotation*
-keepclassmembers class com.music.shazamkit.models.** {
    *** Companion;
}
-keepclasseswithmembers class com.music.shazamkit.models.** {
    kotlinx.serialization.KSerializer serializer(...);
}

## Listen Together & :link Serialization
-keep class hyro.music.bish4l.listentogether.** { *; }
-keepclassmembers class hyro.music.bish4l.listentogether.** {
    *;
}
-keepclassmembers class hyro.music.bish4l.listentogether.** {
    *** Companion;
}
-keepclasseswithmembers class hyro.music.bish4l.listentogether.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class hyro.music.link.** { *; }
-keepclassmembers class hyro.music.link.** {
    *;
}
-keepclassmembers class hyro.music.link.** {
    *** Companion;
}
-keepclasseswithmembers class hyro.music.link.** {
    kotlinx.serialization.KSerializer serializer(...);
}

## Room Database Entities & DAOs
-keep class hyro.music.bish4l.db.** { *; }
-keepclassmembers class hyro.music.bish4l.db.** { *; }

## Models & Serializable classes across all modules
-keep class com.music.innertube.models.** { *; }
-keep class com.music.innertube.pages.** { *; }
-keepclassmembers class com.music.innertube.pages.** { *; }
-keep class com.music.kugou.models.** { *; }
-keep class com.music.lrclib.models.** { *; }
-keep class hyro.music.bish4l.spotify.models.** { *; }
-keep class com.music.simpmusic.models.** { *; }
-keep class com.music.youlyplus.models.** { *; }
-keep class com.music.paxsenix.models.** { *; }
-keep class com.music.betterlyrics.models.** { *; }
-keep class hyro.music.bish4l.unison.models.** { *; }
-keep class hyro.music.bish4l.eq.data.** { *; }
-keep class hyro.music.bish4l.models.** { *; }

-keepclassmembers class com.music.innertube.models.** { *; }
-keepclassmembers class com.music.kugou.models.** { *; }
-keepclassmembers class com.music.lrclib.models.** { *; }
-keepclassmembers class hyro.music.bish4l.spotify.models.** { *; }
-keepclassmembers class com.music.simpmusic.models.** { *; }
-keepclassmembers class com.music.youlyplus.models.** { *; }
-keepclassmembers class com.music.paxsenix.models.** { *; }
-keepclassmembers class com.music.betterlyrics.models.** { *; }
-keepclassmembers class hyro.music.bish4l.unison.models.** { *; }
-keepclassmembers class hyro.music.bish4l.eq.data.** { *; }
-keepclassmembers class hyro.music.bish4l.models.** { *; }

-keepclassmembers class com.music.innertube.models.** { *** Companion; }
-keepclasseswithmembers class com.music.innertube.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.kugou.models.** { *** Companion; }
-keepclasseswithmembers class com.music.kugou.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.lrclib.models.** { *** Companion; }
-keepclasseswithmembers class com.music.lrclib.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class hyro.music.bish4l.spotify.models.** { *** Companion; }
-keepclasseswithmembers class hyro.music.bish4l.spotify.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.simpmusic.models.** { *** Companion; }
-keepclasseswithmembers class com.music.simpmusic.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.youlyplus.models.** { *** Companion; }
-keepclasseswithmembers class com.music.youlyplus.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.paxsenix.models.** { *** Companion; }
-keepclasseswithmembers class com.music.paxsenix.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class com.music.betterlyrics.models.** { *** Companion; }
-keepclasseswithmembers class com.music.betterlyrics.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class hyro.music.bish4l.unison.models.** { *** Companion; }
-keepclasseswithmembers class hyro.music.bish4l.unison.models.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class hyro.music.bish4l.eq.data.** { *** Companion; }
-keepclasseswithmembers class hyro.music.bish4l.eq.data.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclassmembers class hyro.music.bish4l.models.** { *** Companion; }
-keepclasseswithmembers class hyro.music.bish4l.models.** { kotlinx.serialization.KSerializer serializer(...); }

## Media3 / ExoPlayer / Manifest
-keep class androidx.media3.** { *; }
-keepclassmembers class androidx.media3.** { *; }
-keep class * extends androidx.media3.session.MediaSessionService { *; }
-keep class * extends androidx.media3.session.MediaLibraryService { *; }

## AndroidManifest components
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

## Hyro Music Updater
-keep class hyro.music.bish4l.app.updater.** { *; }
-keepclassmembers class hyro.music.bish4l.app.updater.** { *; }

## ViewModels & Local Media
-keep class hyro.music.bish4l.viewmodels.** { *; }
-keepclassmembers class hyro.music.bish4l.viewmodels.** { *; }
-keep class hyro.music.bish4l.localmedia.** { *; }
-keepclassmembers class hyro.music.bish4l.localmedia.** { *; }
