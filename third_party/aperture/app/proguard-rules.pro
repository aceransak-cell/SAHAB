# Add project specific ProGuard rules here.
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    *** Companion;
}
-keep class com.google.mlkit.** { *; }
