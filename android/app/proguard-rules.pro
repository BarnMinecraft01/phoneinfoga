# The gomobile-generated bindings are reached over JNI, so R8 cannot see the
# references and would otherwise strip or rename them.
-keep class go.** { *; }
-keep class com.phoneinfoga.mobile.** { *; }

# Our ScanCallback implementation is invoked from Go.
-keep class * implements com.phoneinfoga.mobile.ScanCallback { *; }

# kotlinx.serialization keeps generated serializers via these members.
-keepclassmembers class ** {
    *** Companion;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
