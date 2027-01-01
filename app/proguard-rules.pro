# Default ProGuard rules.

# junrar: JNI-style bindings and JDK references not used on Android
-keep class com.github.junrar.** { *; }
-dontwarn com.github.junrar.**

# zstd-jni: native methods are bound by name from JNI
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**

# junrar pulls slf4j-api; the optional SLF4J binding is not present on Android
-dontwarn org.slf4j.**

# commons-compress / transitive deps
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.codec.**

-keep class com.example.filemanager.StorageUserService { *; }
-keep class com.example.filemanager.IStorageService** { *; }
