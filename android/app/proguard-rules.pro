# PDFBox can use this optional JPEG 2000 decoder, which the app does not include.
-dontwarn com.gemalto.jp2.**

# The speech library's native code finds these classes and their fields by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Only tar and bzip2 are used from this library. The other formats need parts that the app does not include.
-dontwarn org.apache.commons.compress.**

# ML Kit, which reads photos, creates these classes by name. Without their constructors the release cannot read a photo.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
