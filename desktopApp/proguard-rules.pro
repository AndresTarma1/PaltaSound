# Reglas ProGuard de PaltaSound, sobre los defaults del plugin y las consumer
# rules de cada librería (`consumerRules = true`).
# Estrategia conservadora: mantener entry points y todo lo que se resuelva por
# reflexión (serialización, SQLDelight, DataStore/protobuf, DI, navigation),
# dejar que el shrink pode el resto.

# Entry point (el plugin ya lo conserva, pero explícito no hace daño).
-keep class example.nucleus.MainKt {
    public static void main(java.lang.String[]);
}

# Métodos nativos: nunca renombrar ni eliminar (FFM/JNA los enlazan por nombre).
-keepclasseswithmembernames class * {
    native <methods>;
}

# Anotaciones y genéricos: los necesita kotlinx.serialization y el runtime.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# kotlinx.serialization: serializers generados y módulos polimórficos.
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.internal.GeneratedSerializer get$serializer();
}

# SQLDelight: base generada + drivers (se instancian por nombre).
-keep class example.nucleus.db.** { *; }
-keep class app.cash.sqldelight.** { *; }
# sqlite-jdbc registra funciones por reflexión (Function, ProgressHandler…):
# sin esto, NoClassDefFoundError al abrir la DB.
-keep class org.sqlite.** { *; }

# DataStore + protobuf (acceso reflectivo a esquemas y Unsafe).
-keep class androidx.datastore.** { *; }
-keep class com.google.protobuf.** { *; }

# Koin / Decompose / Coil: conservadores; sus consumer rules cubren lo suyo,
# esto solo evita que el optimizer toque puntos de extensión por nombre.
-keep class org.koin.** { *; }
-keep class com.arkivanov.decompose.** { *; }
-keep class coil3.** { *; }

# Jewel (decorated window): igual que el Lab — painters sellados y enums que
# resuelve por nombre el Markdown renderer.
-keepattributes PermittedSubclasses
-keep class org.jetbrains.jewel.ui.painter.** { *; }
-keep class org.nibor.autolink.** { *; }
-keep enum org.nibor.autolink.** { *; }
-keep class org.commonmark.ext.autolink.** { *; }

# Integraciones opcionales que varias librerías prueban por Class.forName
# (Conscrypt, SLF4J, JBR…). Si falta alguna, que no muera el build.
-dontwarn **
