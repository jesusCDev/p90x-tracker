# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
# ---- Gson backup payload ----------------------------------------------------
# BackupManager serialises these with reflection. R8 renames fields by default,
# which makes every release-build backup unreadable by any other build.
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-keep class com.allvens.p90xtracker.data.BackupManager$BackupData { *; }
-keep class com.allvens.p90xtracker.data.BackupManager$BackupSettings { *; }
-keep class com.allvens.p90xtracker.data.model.UserPlan { *; }
-keep class com.allvens.p90xtracker.data.model.DayProgress { *; }
-keepclassmembers enum com.allvens.p90xtracker.data.model.** { *; }

# Gson internals
-dontwarn sun.misc.Unsafe
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Crash reports are useless without these.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
