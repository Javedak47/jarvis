# Sherpa-ONNX 1.13.8 exposes JNI-backed Kotlin wrappers. Keep wrapper names and
# members stable for native method lookup while still allowing R8 optimization.
-keep,allowoptimization class com.k2fsa.sherpa.onnx.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Anthropic Java SDK 2.34.0 uses Jackson reflection. The SDK's anthropic-java-core
# artifact publishes its own consumer rules (automatically merged by R8); these
# narrow annotation rules are a defensive fallback for generated model members.
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod,MethodParameters,RuntimeVisibleParameterAnnotations,RuntimeInvisibleParameterAnnotations
-keep,allowoptimization @com.fasterxml.jackson.annotation.JsonTypeName class * { *; }
-keepclassmembers,allowoptimization class * {
    @com.fasterxml.jackson.annotation.JsonProperty <fields>;
    @com.fasterxml.jackson.annotation.JsonProperty <methods>;
}
-keepclassmembers,allowoptimization class * {
    @com.fasterxml.jackson.annotation.JsonCreator <init>(...);
    @com.fasterxml.jackson.annotation.JsonCreator <methods>;
}

# OkHttp 4.12.0 and Okio ship META-INF/proguard consumer rules; R8 consumes
# those automatically. Do not keep okhttp3.** wholesale: it defeats shrinking.
#
# Gemini integration is currently implemented in Jarvis code (GeminiModels +
# OkHttp/JSONObject), not the Google GenAI SDK. No speculative SDK keep rule is
# added; if a reflective SDK dependency is introduced, add its published rules.
