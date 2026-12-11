# Default ProGuard rules.

# junrar: JNI-style bindings and JDK references not used on Android
-keep class com.github.junrar.** { *; }
-dontwarn com.github.junrar.**

# zstd-jni: native methods are bound by name from JNI
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**

# commons-compress / transitive deps
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.codec.**
