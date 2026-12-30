# Emaki R8 keep rules (E8-03).
#
# Keep rules are added only with a documented source and validated by a release smoke run.
# Library consumer rules already cover most of the stack:
# - Hilt/Dagger: hilt-android and dagger AARs ship consumer rules; the Hilt Gradle plugin also
#   generates component/aggregation rules during the build.
# - Room: room-runtime ships consumer rules that keep RoomDatabase implementations and DAOs.
# - OkHttp: okhttp ships META-INF/proguard/okhttp3.pro for optional TLS providers/platforms.
# - Coil: coil runtime ships consumer rules for its components.
# - Compose / Navigation 3 / WorkManager / DataStore: consumer rules shipped by each AAR.

# kotlinx.serialization: generated serializers are looked up via `serializer()`/Companion
# members and `$$serializer` classes when decoding @Serializable routes and cookie snapshots.
# Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/README.md#kotlinxserialization
-if @kotlinx.serialization.Serializable class **
-keep,allowobfuscation,allowoptimization class <1>$$serializer { *; }
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-keepclassmembers class <1> {
    static <1>$serializer* serializer(...);
}
-dontnote kotlinx.serialization.**
