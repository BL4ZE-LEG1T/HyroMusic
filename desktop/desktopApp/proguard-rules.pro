# The release build only drops unused parts of the interface toolkit. Everything else stays whole:
# the app, the extractors, Ktor, JNA and the Firebase-less link code find classes by name while
# running, and a class missing there only shows up as a crash on someone's PC.
-keep class !androidx.compose.**,!androidx.lifecycle.**,!androidx.collection.**,** { *; }

# Found by name inside the toolkit itself.
-keep class androidx.compose.ui.platform.** { *; }
-keep class androidx.compose.ui.awt.** { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.lifecycle.** { *; }

# Readable error logs and working generics, annotations and serializers.
-keepattributes *

# Optional parts of libraries that are not used on desktop.
-dontwarn **
-dontnote **
