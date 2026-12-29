# Reglas de R8 para la versión de Google Play (T8.6).

# MediaPipe carga sus clases por nombre desde código nativo (JNI) y usa protobuf: si R8 las renombra o las quita,
# el reconocedor no arranca.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.auto.value.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**

# Grabaciones del motor (kotlinx.serialization): los serializadores generados se buscan por su nombre.
-keepclassmembers class dev.manito.** {
    *** Companion;
}
-keepclasseswithmembers class dev.manito.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.manito.**$$serializer { *; }

# Las líneas de los errores siguen siendo legibles en Play Console (con el archivo de mapeo).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
