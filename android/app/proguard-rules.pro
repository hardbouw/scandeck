# ML Kit finds its parts by class name from the manifest and creates them with their empty
# constructor. R8 full mode removes that constructor, and the scanner then crashes in release
# builds only ("Could not instantiate ...CommonComponentRegistrar").
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
