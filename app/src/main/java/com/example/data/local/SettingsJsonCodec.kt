package com.example.data.local

import com.example.data.model.TaskListProfile
import com.example.data.model.WebDavConfig
import java.math.BigDecimal
import java.util.Locale

data class ExportableSettingsSnapshot(
    val serverUrl: String = "http://192.168.1.116/dav/todo/todo.txt",
    val doneUrl: String = "http://192.168.1.116/dav/todo/done.txt",
    val proxyUrl: String = "http://192.168.1.116:94",
    val useProxy: Boolean = false,
    val davUser: String = "",
    val davPass: String = "",
    val theme: String = "light",
    val showImages: Boolean = true,
    val showFavicons: Boolean = true,
    val notifEnabled: Boolean = true,
    val notifOnStart: Boolean = true,
    val notifOnDue: Boolean = true,
    val notifDaysBefore: Int = 1,
    val notifDefaultTime: String = "09:00",
    val pinnedTags: List<String> = emptyList(),
    val showPinActions: Boolean = false,
    val appFontScale: Float = 1.0f,
    val extraLists: List<TaskListProfile> = emptyList(),
    val activeListId: String = TaskListProfile.DEFAULT_LIST_ID,
    val mainListName: String = "Principal",
    val openOnDashboard: Boolean = false,
    val audioTranscriptionUrl: String = "http://192.168.1.116:8439/",
    val sttWhisperWebDavUrl: String = WebDavConfig.DEFAULT_STT_WHISPER_WEBDAV_URL,
    val sttOnnxWebDavUrl: String = "",
    val sttSelectedModelId: String = "",
    val sttLanguage: String = "es",
    val sttTrimSilences: Boolean = true,
    val sttFastMode: Boolean = false,
    val sttSegmentMinutes: Int = 0,
    val diagnosticLogsEnabled: Boolean = false
)

/**
 * Pure Kotlin strict JSON encoder/decoder for user preferences.
 * Preserves exact parameter names and native JSON data types (boolean, int, float, string, array, object)
 * and validates structure and types before any DataStore mutation occurs.
 */
object SettingsJsonCodec {

    private val ALLOWED_THEMES = setOf("light", "dark", "system")

    private val KNOWN_KEYS = setOf(
        "server_url",
        "done_url",
        "proxy_url",
        "use_proxy",
        "dav_user",
        "dav_pass",
        "theme",
        "show_images",
        "show_favicons",
        "notif_enabled",
        "notif_on_start",
        "notif_on_due",
        "notif_days_before",
        "notif_default_time",
        "pinned_tags",
        "show_pin_actions",
        "app_font_scale",
        "extra_lists",
        "active_list_id",
        "main_list_name",
        "open_on_dashboard",
        "audio_transcription_url",
        "stt_whisper_webdav_url",
        "stt_onnx_webdav_url",
        "stt_selected_model_id",
        "stt_language",
        "stt_trim_silences",
        "stt_fast_mode",
        "stt_segment_minutes",
        "diagnostic_logs_enabled"
    )

    fun encode(snapshot: ExportableSettingsSnapshot): String {
        val sb = StringBuilder()
        sb.append("{\n")
        val entries = listOf(
            jsonEntry("server_url", quoteString(snapshot.serverUrl)),
            jsonEntry("done_url", quoteString(snapshot.doneUrl)),
            jsonEntry("proxy_url", quoteString(snapshot.proxyUrl)),
            jsonEntry("use_proxy", snapshot.useProxy.toString()),
            jsonEntry("dav_user", quoteString(snapshot.davUser)),
            jsonEntry("dav_pass", quoteString(snapshot.davPass)),
            jsonEntry("theme", quoteString(snapshot.theme)),
            jsonEntry("show_images", snapshot.showImages.toString()),
            jsonEntry("show_favicons", snapshot.showFavicons.toString()),
            jsonEntry("notif_enabled", snapshot.notifEnabled.toString()),
            jsonEntry("notif_on_start", snapshot.notifOnStart.toString()),
            jsonEntry("notif_on_due", snapshot.notifOnDue.toString()),
            jsonEntry("notif_days_before", snapshot.notifDaysBefore.toString()),
            jsonEntry("notif_default_time", quoteString(snapshot.notifDefaultTime)),
            jsonEntry("pinned_tags", encodeStringArray(snapshot.pinnedTags, indent = 2)),
            jsonEntry("show_pin_actions", snapshot.showPinActions.toString()),
            jsonEntry("app_font_scale", formatFloat(snapshot.appFontScale)),
            jsonEntry("extra_lists", encodeExtraLists(snapshot.extraLists, indent = 2)),
            jsonEntry("active_list_id", quoteString(snapshot.activeListId)),
            jsonEntry("main_list_name", quoteString(snapshot.mainListName)),
            jsonEntry("open_on_dashboard", snapshot.openOnDashboard.toString()),
            jsonEntry("audio_transcription_url", quoteString(snapshot.audioTranscriptionUrl)),
            jsonEntry("stt_whisper_webdav_url", quoteString(snapshot.sttWhisperWebDavUrl)),
            jsonEntry("stt_onnx_webdav_url", quoteString(snapshot.sttOnnxWebDavUrl)),
            jsonEntry("stt_selected_model_id", quoteString(snapshot.sttSelectedModelId)),
            jsonEntry("stt_language", quoteString(snapshot.sttLanguage)),
            jsonEntry("stt_trim_silences", snapshot.sttTrimSilences.toString()),
            jsonEntry("stt_fast_mode", snapshot.sttFastMode.toString()),
            jsonEntry("stt_segment_minutes", snapshot.sttSegmentMinutes.toString()),
            jsonEntry("diagnostic_logs_enabled", snapshot.diagnosticLogsEnabled.toString())
        )
        sb.append(entries.joinToString(",\n"))
        sb.append("\n}")
        return sb.toString()
    }

    fun decodeAndValidate(
        rawJson: String,
        baseSnapshot: ExportableSettingsSnapshot
    ): Result<ExportableSettingsSnapshot> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("El contenido JSON está vacío"))
        }

        val root = try {
            val parsed = StrictJsonParser(trimmed).parseRootObject()
            parsed
        } catch (e: IllegalArgumentException) {
            return Result.failure(IllegalArgumentException("JSON inválido: ${e.message}"))
        }

        if (root.isEmpty()) {
            return Result.failure(IllegalArgumentException("El objeto JSON no contiene ningún parámetro"))
        }

        for (key in root.keys) {
            if (!KNOWN_KEYS.contains(key)) {
                return Result.failure(IllegalArgumentException("Parámetro desconocido o no compatible: '$key'"))
            }
        }

        return try {
            var current = baseSnapshot
            root.forEach { (key, value) ->
                current = when (key) {
                    "server_url" -> current.copy(serverUrl = requireString(key, value))
                    "done_url" -> current.copy(doneUrl = requireString(key, value))
                    "proxy_url" -> current.copy(proxyUrl = requireString(key, value))
                    "use_proxy" -> current.copy(useProxy = requireBoolean(key, value))
                    "dav_user" -> current.copy(davUser = requireString(key, value))
                    "dav_pass" -> current.copy(davPass = requireString(key, value))
                    "theme" -> {
                        val themeVal = requireString(key, value).trim().lowercase()
                        if (!ALLOWED_THEMES.contains(themeVal)) {
                            throw IllegalArgumentException("El parámetro 'theme' debe ser 'light', 'dark' o 'system'")
                        }
                        current.copy(theme = themeVal)
                    }
                    "show_images" -> current.copy(showImages = requireBoolean(key, value))
                    "show_favicons" -> current.copy(showFavicons = requireBoolean(key, value))
                    "notif_enabled" -> current.copy(notifEnabled = requireBoolean(key, value))
                    "notif_on_start" -> current.copy(notifOnStart = requireBoolean(key, value))
                    "notif_on_due" -> current.copy(notifOnDue = requireBoolean(key, value))
                    "notif_days_before" -> {
                        val days = requireInt(key, value)
                        if (days < 0 || days > 365) {
                            throw IllegalArgumentException("El parámetro 'notif_days_before' debe estar entre 0 y 365")
                        }
                        current.copy(notifDaysBefore = days)
                    }
                    "notif_default_time" -> {
                        val t = requireString(key, value).trim()
                        if (!t.matches(Regex("""^([01]?\d|2[0-3]):[0-5]\d$"""))) {
                            throw IllegalArgumentException("El parámetro 'notif_default_time' debe tener formato HH:MM")
                        }
                        current.copy(notifDefaultTime = t)
                    }
                    "pinned_tags" -> current.copy(pinnedTags = requireStringList(key, value))
                    "show_pin_actions" -> current.copy(showPinActions = requireBoolean(key, value))
                    "app_font_scale" -> {
                        val scale = requireFloat(key, value)
                        if (scale.isNaN() || scale < 0.5f || scale > 2.5f) {
                            throw IllegalArgumentException("El parámetro 'app_font_scale' debe estar entre 0.5 y 2.5")
                        }
                        current.copy(appFontScale = scale.coerceIn(0.75f, 1.55f))
                    }
                    "extra_lists" -> current.copy(extraLists = requireExtraLists(key, value))
                    "active_list_id" -> {
                        val activeId = requireString(key, value).trim()
                        if (activeId.isEmpty()) {
                            throw IllegalArgumentException("El parámetro 'active_list_id' no puede estar vacío")
                        }
                        current.copy(activeListId = activeId)
                    }
                    "main_list_name" -> {
                        val name = requireString(key, value).trim()
                        if (name.isEmpty()) {
                            throw IllegalArgumentException("El parámetro 'main_list_name' no puede estar vacío")
                        }
                        current.copy(mainListName = name)
                    }
                    "open_on_dashboard" -> current.copy(openOnDashboard = requireBoolean(key, value))
                    "audio_transcription_url" -> current.copy(audioTranscriptionUrl = requireString(key, value))
                    "stt_whisper_webdav_url" -> current.copy(sttWhisperWebDavUrl = requireString(key, value))
                    "stt_onnx_webdav_url" -> current.copy(sttOnnxWebDavUrl = requireString(key, value))
                    "stt_selected_model_id" -> current.copy(sttSelectedModelId = requireString(key, value))
                    "stt_language" -> {
                        val lang = requireString(key, value).trim().lowercase()
                        if (lang.isEmpty()) {
                            throw IllegalArgumentException("El parámetro 'stt_language' no puede estar vacío")
                        }
                        current.copy(sttLanguage = lang)
                    }
                    "stt_trim_silences" -> current.copy(sttTrimSilences = requireBoolean(key, value))
                    "stt_fast_mode" -> current.copy(sttFastMode = requireBoolean(key, value))
                    "stt_segment_minutes" -> {
                        val mins = requireInt(key, value)
                        if (mins < 0 || mins > 180) {
                            throw IllegalArgumentException("El parámetro 'stt_segment_minutes' debe estar entre 0 y 180")
                        }
                        current.copy(sttSegmentMinutes = mins)
                    }
                    "diagnostic_logs_enabled" -> current.copy(diagnosticLogsEnabled = requireBoolean(key, value))
                    else -> current
                }
            }
            Result.success(current)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }

    private fun requireString(key: String, value: JsonNode): String {
        return (value as? JsonNode.Str)?.value
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser una cadena de texto (String)")
    }

    private fun requireBoolean(key: String, value: JsonNode): Boolean {
        return (value as? JsonNode.Bool)?.value
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser un booleano (true o false)")
    }

    private fun requireInt(key: String, value: JsonNode): Int {
        val num = (value as? JsonNode.Num)
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser un número entero")
        return try {
            num.decimal.intValueExact()
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException("El parámetro '$key' debe ser un número entero sin decimales")
        }
    }

    private fun requireFloat(key: String, value: JsonNode): Float {
        val num = (value as? JsonNode.Num)
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser un número decimal o entero")
        return num.decimal.toFloat()
    }

    private fun requireStringList(key: String, value: JsonNode): List<String> {
        val arr = (value as? JsonNode.Arr)
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser una lista JSON (Array)")
        return arr.items.mapIndexed { idx, elem ->
            (elem as? JsonNode.Str)?.value?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("El elemento $idx de '$key' debe ser una cadena de texto no vacía")
        }
    }

    private fun requireExtraLists(key: String, value: JsonNode): List<TaskListProfile> {
        val arr = (value as? JsonNode.Arr)
            ?: throw IllegalArgumentException("El parámetro '$key' debe ser una lista JSON (Array)")
        return arr.items.mapIndexed { idx, elem ->
            val obj = (elem as? JsonNode.Obj)?.fields
                ?: throw IllegalArgumentException("El elemento $idx de '$key' debe ser un objeto JSON")
            val id = requireString("extra_lists[$idx].id", obj["id"] ?: JsonNode.Null)
            val name = requireString("extra_lists[$idx].name", obj["name"] ?: JsonNode.Null)
            val serverUrl = requireString("extra_lists[$idx].serverUrl", obj["serverUrl"] ?: JsonNode.Null)
            val doneUrl = requireString("extra_lists[$idx].doneUrl", obj["doneUrl"] ?: JsonNode.Str(""))
            val useSame = obj["useSameServerAuth"]?.let { requireBoolean("extra_lists[$idx].useSameServerAuth", it) } ?: true
            val username = obj["username"]?.let { requireString("extra_lists[$idx].username", it) } ?: ""
            val password = obj["password"]?.let { requireString("extra_lists[$idx].password", it) } ?: ""
            val useProxy = obj["useProxy"]?.let { requireBoolean("extra_lists[$idx].useProxy", it) } ?: false
            val proxyUrl = obj["proxyUrl"]?.let { requireString("extra_lists[$idx].proxyUrl", it) } ?: "http://192.168.1.116:94"
            if (id.isBlank() || name.isBlank() || serverUrl.isBlank()) {
                throw IllegalArgumentException("El elemento $idx de 'extra_lists' debe tener id, name y serverUrl no vacíos")
            }
            TaskListProfile(
                id = id.trim(),
                name = name.trim(),
                serverUrl = serverUrl.trim(),
                doneUrl = doneUrl.trim(),
                useSameServerAuth = useSame,
                username = username,
                password = password,
                useProxy = useProxy,
                proxyUrl = proxyUrl
            )
        }
    }

    private fun jsonEntry(key: String, rawValue: String): String =
        "  ${quoteString(key)}: $rawValue"

    private fun formatFloat(value: Float): String {
        val normalized = String.format(Locale.US, "%.4f", value)
            .trimEnd('0')
            .let { if (it.endsWith('.')) "${it}0" else it }
        return normalized
    }

    private fun encodeStringArray(items: List<String>, indent: Int): String {
        if (items.isEmpty()) return "[]"
        val pad = " ".repeat(indent + 2)
        val closePad = " ".repeat(indent)
        return "[\n" + items.joinToString(",\n") { "$pad${quoteString(it)}" } + "\n$closePad]"
    }

    private fun encodeExtraLists(lists: List<TaskListProfile>, indent: Int): String {
        if (lists.isEmpty()) return "[]"
        val itemPad = " ".repeat(indent + 2)
        val propPad = " ".repeat(indent + 4)
        val closePad = " ".repeat(indent)
        val body = lists.joinToString(",\n") { profile ->
            buildString {
                append("$itemPad{\n")
                append("$propPad\"id\": ${quoteString(profile.id)},\n")
                append("$propPad\"name\": ${quoteString(profile.name)},\n")
                append("$propPad\"serverUrl\": ${quoteString(profile.serverUrl)},\n")
                append("$propPad\"doneUrl\": ${quoteString(profile.doneUrl)},\n")
                append("$propPad\"useSameServerAuth\": ${profile.useSameServerAuth},\n")
                append("$propPad\"username\": ${quoteString(profile.username)},\n")
                append("$propPad\"password\": ${quoteString(profile.password)},\n")
                append("$propPad\"useProxy\": ${profile.useProxy},\n")
                append("$propPad\"proxyUrl\": ${quoteString(profile.proxyUrl)}\n")
                append("$itemPad}")
            }
        }
        return "[\n$body\n$closePad]"
    }

    private fun quoteString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private sealed interface JsonNode {
        data object Null : JsonNode
        data class Bool(val value: Boolean) : JsonNode
        data class Num(val decimal: BigDecimal) : JsonNode
        data class Str(val value: String) : JsonNode
        data class Arr(val items: List<JsonNode>) : JsonNode
        data class Obj(val fields: Map<String, JsonNode>) : JsonNode
    }

    private class StrictJsonParser(private val src: String) {
        private var pos = 0

        fun parseRootObject(): Map<String, JsonNode> {
            skipWhitespace()
            if (pos >= src.length || src[pos] != '{') {
                throw IllegalArgumentException("El JSON debe comenzar con '{'")
            }
            val obj = parseObject()
            skipWhitespace()
            if (pos < src.length) {
                throw IllegalArgumentException("Caracteres inesperados después del cierre '}' en la posición $pos")
            }
            return obj.fields
        }

        private fun parseValue(): JsonNode {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Fin inesperado del JSON")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonNode.Str(parseString())
                't' -> parseLiteral("true", JsonNode.Bool(true))
                'f' -> parseLiteral("false", JsonNode.Bool(false))
                'n' -> parseLiteral("null", JsonNode.Null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Carácter inesperado '$c' en la posición $pos")
            }
        }

        private fun parseObject(): JsonNode.Obj {
            pos++ // '{'
            skipWhitespace()
            val map = linkedMapOf<String, JsonNode>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return JsonNode.Obj(map)
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') {
                    throw IllegalArgumentException("Se esperaba una clave entre comillas en la posición $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') {
                    throw IllegalArgumentException("Se esperaba ':' después de la clave '$key'")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Objeto sin cerrar")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonNode.Obj(map)
                    }
                    else -> throw IllegalArgumentException("Se esperaba ',' o '}' en la posición $pos")
                }
            }
        }

        private fun parseArray(): JsonNode.Arr {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<JsonNode>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return JsonNode.Arr(list)
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Lista JSON sin cerrar")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonNode.Arr(list)
                    }
                    else -> throw IllegalArgumentException("Se esperaba ',' o ']' en la posición $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Escape incompleto en cadena")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Escape unicode incompleto")
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Escape unicode inválido: \\u$hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Secuencia de escape inválida: \\$esc")
                        }
                    }
                    else -> {
                        if (c.code < 0x20) {
                            throw IllegalArgumentException("Carácter de control sin escapar dentro de cadena")
                        }
                        sb.append(c)
                    }
                }
            }
            throw IllegalArgumentException("Cadena sin cerrar")
        }

        private fun parseLiteral(expected: String, node: JsonNode): JsonNode {
            if (!src.startsWith(expected, pos)) {
                throw IllegalArgumentException("Token inesperado en la posición $pos")
            }
            pos += expected.length
            return node
        }

        private fun parseNumber(): JsonNode.Num {
            val start = pos
            if (src[pos] == '-') pos++
            if (pos >= src.length || !src[pos].isDigit()) {
                throw IllegalArgumentException("Número inválido en la posición $start")
            }
            if (src[pos] == '0') {
                pos++
            } else {
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && src[pos] == '.') {
                pos++
                if (pos >= src.length || !src[pos].isDigit()) {
                    throw IllegalArgumentException("Número decimal inválido en la posición $start")
                }
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= src.length || !src[pos].isDigit()) {
                    throw IllegalArgumentException("Exponente inválido en la posición $start")
                }
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val raw = src.substring(start, pos)
            val decimal = runCatching { BigDecimal(raw) }.getOrNull()
                ?: throw IllegalArgumentException("Número inválido: $raw")
            return JsonNode.Num(decimal)
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
