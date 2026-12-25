# Retrofit service methods use runtime annotations and Gson reads API fields by name.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keep interface cn.cloudscape.weather.data.** { *; }
-keep class cn.cloudscape.weather.data.** { *; }
