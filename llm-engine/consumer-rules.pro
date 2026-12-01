# The JNI bridge calls TokenSink.onToken(byte[]) by name on whatever object Kotlin passes in.
-keep interface ai.mindroid.llm.TokenSink { *; }
-keepclassmembers class * implements ai.mindroid.llm.TokenSink {
    boolean onToken(byte[]);
}
