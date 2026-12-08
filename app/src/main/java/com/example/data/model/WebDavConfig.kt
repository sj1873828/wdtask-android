package com.example.data.model

/**
 * Configuration options for connecting to the remote WebDAV server and optional proxy.
 */
data class WebDavConfig(
    val serverUrl: String = "http://192.168.1.116/dav/todo/todo.txt",
    val doneUrl: String = "http://192.168.1.116/dav/todo/done.txt",
    val proxyUrl: String = "http://192.168.1.116:94",
    val useProxy: Boolean = false,
    val username: String = "",
    val password: String = "",
    val autoSync: Boolean = true,
    val syncIntervalMinutes: Int = 15,
    val showImages: Boolean = true,
    val showFavicons: Boolean = true,
    val audioTranscriptionUrl: String = "http://192.168.1.116:8439/",
    val sttWhisperWebDavUrl: String = DEFAULT_STT_WHISPER_WEBDAV_URL,
    val sttOnnxWebDavUrl: String = ""
) {
    companion object {
        const val DEFAULT_STT_WHISPER_WEBDAV_URL = "http://192.168.1.116/dav/llm-modelos/transcribir/"
    }
}
