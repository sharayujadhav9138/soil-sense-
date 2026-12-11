# SoilSense Android Production ProGuard / R8 Rules
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
}
-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.** { *; }
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
