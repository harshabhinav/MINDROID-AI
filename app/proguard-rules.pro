# Vosk reaches its native library through JNA, which binds by reflection: native method names,
# Structure fields and callback interfaces must survive shrinking. Neither AAR ships its own rules.
-dontwarn java.awt.**
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-keep class org.vosk.** { *; }
