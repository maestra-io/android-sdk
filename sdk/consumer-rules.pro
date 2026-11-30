-keepclassmembers class io.maestra.mobile_sdk.models** { *; }
-keep class io.maestra.mobile_sdk.MaestraConfiguration { *; }
-keep class io.maestra.mobile_sdk.pushes.PushAction { *; }
-keepclassmembers class io.maestra.mobile_sdk.inapp.data.dto.** { *; }
-keep class io.maestra.mobile_sdk.inapp.domain.models** { *; }

-keepclasseswithmembers,allowobfuscation class io.maestra.** {
    @com.google.gson.annotations.SerializedName <fields>;
    <init>(...);
}

-keepclassmembers class io.maestra.** {
    <init>(...);
    <fields>;
}
