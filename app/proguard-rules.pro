# Autor: Ángel
# Clases JNI de transcripción local: no ofuscar.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class dev.ffmpegkit.whisper.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn dev.ffmpegkit.whisper.**
