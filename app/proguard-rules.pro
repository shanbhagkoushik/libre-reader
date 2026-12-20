# Keep PdfBox-Android, FontBox, Harmony, and BouncyCastle classes/resources for minified release builds
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn org.apache.commons.logging.**

# Keep SQLCipher JNI bindings and WebView JavaScript bridge methods
-keep class net.sqlcipher.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
