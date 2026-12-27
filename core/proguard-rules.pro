# kotlinx.serialization, OkHttp, Coil and Media3 ship their own R8 rules.
# Read by reflection in PlaybackManager (debug overrides).
-keep class android.os.SystemProperties { *; }
# Called from and into Go (tailscale/go).
-keep class tailnet.** { *; }
-keep class go.** { *; }
