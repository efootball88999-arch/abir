# WebRTC
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep attributes required for Firestore reflection, Kotlin metadata, and generic types
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, Exceptions

# Firestore data models & @Keep classes
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.model.** { *; }
-keep class com.example.model.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
}

# Firebase, App Check, & ML Kit
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.mlkit.**
-keep class com.google.mlkit.nl.translate.** { *; }
-keep class com.google.mlkit.nl.languageid.** { *; }

# ZXing QR code
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Kotlin coroutines
-dontwarn kotlinx.coroutines.**
