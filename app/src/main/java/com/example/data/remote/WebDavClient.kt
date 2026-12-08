package com.example.data.remote

import com.example.data.model.WebDavConfig
import com.example.logging.DiagnosticLogStore
import com.example.logging.DiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Challenge
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class HttpStatusException(val code: Int, message: String) : IOException(message)

private class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val key = url.host.lowercase(Locale.US)
        val list = store.getOrPut(key) { mutableListOf() }
        synchronized(list) {
            val now = System.currentTimeMillis()
            list.removeAll { it.expiresAt < now }
            cookies.forEach { incoming ->
                list.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                if (incoming.expiresAt >= now) {
                    list.add(incoming)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val key = url.host.lowercase(Locale.US)
        val list = store[key] ?: return emptyList()
        val now = System.currentTimeMillis()
        synchronized(list) {
            list.removeAll { it.expiresAt < now }
            return list.filter { it.matches(url) }
        }
    }
}

class WebDavClient(
    private val baseOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .cookieJar(InMemoryCookieJar())
        .build()
) {

    data class Connection404Diagnosis(
        val originalUrl: String,
        val directStatusCode: Int?,
        val directServerHeader: String? = null,
        val directPoweredBy: String? = null,
        val directContentType: String? = null,
        val isExpressNotFound: Boolean = false,
        val workingProxyConfig: WebDavConfig? = null,
        val proxyStatusCode: Int? = null,
        val suggestedTodoUrl: String? = null,
        val suggestedDoneUrl: String? = null,
        val suggestedUseProxy: Boolean? = null,
        val summaryMessage: String
    )

    companion object {
        private const val MAX_MANUAL_REDIRECTS = 3
        private const val USER_AGENT = "wdtask-android/1.0"

        fun normalizeUrl(url: String): String {
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return ""
            return if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                "http://$trimmed"
            } else {
                trimmed
            }
        }

        /**
         * Resolves the `audio/` subfolder inside the directory containing `todo.txt`.
         */
        fun resolveAudioDirUrl(serverUrl: String): String =
            resolveSubfolderDirUrl(serverUrl, "audio")

        fun resolveAudioFileUrl(serverUrl: String, audioRef: String): String =
            resolveSubfolderFileUrl(serverUrl, "audio", audioRef)

        /**
         * Resolves the `imagen/` subfolder inside the directory containing `todo.txt`.
         */
        fun resolveImageDirUrl(serverUrl: String): String =
            resolveSubfolderDirUrl(serverUrl, "imagen")

        fun resolveImageFileUrl(serverUrl: String, imageRef: String): String =
            resolveSubfolderFileUrl(serverUrl, "imagen", imageRef)

        fun resolveTodoFileUrl(serverUrl: String, defaultFilename: String = "todo.txt"): String {
            val raw = normalizeUrl(serverUrl)
            if (raw.isEmpty()) return ""
            if (raw.endsWith("/")) return "$raw$defaultFilename"

            val httpUrl = raw.toHttpUrlOrNull()
            if (httpUrl != null) {
                val segments = httpUrl.pathSegments.filter { it.isNotEmpty() }
                val lastSeg = segments.lastOrNull().orEmpty()
                return if (segments.isEmpty() || !lastSeg.contains('.')) {
                    "${raw.trimEnd('/')}/$defaultFilename"
                } else {
                    raw
                }
            }

            val path = runCatching { URI(raw).rawPath.orEmpty() }.getOrDefault("")
            val lastSeg = path.trimEnd('/').substringAfterLast('/')
            return if (path.isEmpty() || path == "/" || !lastSeg.contains('.')) {
                "${raw.trimEnd('/')}/$defaultFilename"
            } else {
                raw
            }
        }

        fun resolveSiblingFileUrl(serverUrl: String, filename: String): String {
            val raw = normalizeUrl(serverUrl)
            if (raw.isEmpty()) return ""
            if (raw.endsWith("/")) return "$raw$filename"

            val httpUrl = raw.toHttpUrlOrNull()
            if (httpUrl != null) {
                val segments = httpUrl.pathSegments.filter { it.isNotEmpty() }
                val lastSeg = segments.lastOrNull().orEmpty()
                val dir = if (segments.isNotEmpty() && lastSeg.contains('.')) {
                    raw.substringBeforeLast('/')
                } else {
                    raw.trimEnd('/')
                }
                return "$dir/$filename"
            }

            val cleaned = raw.trimEnd('/')
            val path = runCatching { URI(cleaned).rawPath.orEmpty() }.getOrDefault("")
            val lastSeg = path.trimEnd('/').substringAfterLast('/')
            val dir = if (lastSeg.contains('.')) cleaned.substringBeforeLast('/') else cleaned
            return "$dir/$filename"
        }

        private fun resolveSubfolderDirUrl(serverUrl: String, subfolderName: String): String {
            val normalized = normalizeUrl(serverUrl).trimEnd('/')
            if (normalized.isEmpty()) return ""
            val todoParentDir = resolveParentDirWithoutSlash(normalized)
            return if (todoParentDir.endsWith("/$subfolderName", ignoreCase = true)) {
                "$todoParentDir/"
            } else {
                "$todoParentDir/$subfolderName/"
            }
        }

        private fun resolveParentDirWithoutSlash(normalizedWithoutTrailingSlash: String): String {
            val httpUrl = normalizedWithoutTrailingSlash.toHttpUrlOrNull()
            if (httpUrl != null) {
                val segments = httpUrl.pathSegments.filter { it.isNotEmpty() }
                val lastSeg = segments.lastOrNull().orEmpty()
                return if (segments.isNotEmpty() && lastSeg.contains('.')) {
                    normalizedWithoutTrailingSlash.substringBeforeLast('/')
                } else {
                    normalizedWithoutTrailingSlash
                }
            }
            val lastSegment = normalizedWithoutTrailingSlash.substringAfterLast('/')
            return if (lastSegment.contains('.')) {
                normalizedWithoutTrailingSlash.substringBeforeLast('/')
            } else {
                normalizedWithoutTrailingSlash
            }
        }

        private fun resolveSubfolderFileUrl(
            serverUrl: String,
            subfolderName: String,
            fileRef: String
        ): String {
            val dirUrl = resolveSubfolderDirUrl(serverUrl, subfolderName)
            if (dirUrl.isEmpty()) return ""
            val fileName = fileRef.trim().substringAfterLast('/').trim()
            if (fileName.isEmpty()) return ""
            return dirUrl + fileName
        }

        internal fun buildDigestAuthHeader(
            challenge: Challenge,
            method: String,
            uriPath: String,
            username: String,
            password: String,
            ncCount: Int = 1
        ): String? {
            if (!challenge.scheme.equals("Digest", ignoreCase = true)) return null
            val params = challenge.authParams
            val realm = params["realm"] ?: return null
            val nonce = params["nonce"] ?: return null
            val algorithm = params["algorithm"] ?: "MD5"
            val qopRaw = params["qop"]
            val opaque = params["opaque"]

            val hashAlgo = when {
                algorithm.startsWith("SHA-256", ignoreCase = true) -> "SHA-256"
                else -> "MD5"
            }

            fun hashHex(input: String): String {
                val digest = MessageDigest.getInstance(hashAlgo).digest(input.toByteArray(Charsets.UTF_8))
                return digest.joinToString("") { b -> String.format(Locale.US, "%02x", b.toInt() and 0xff) }
            }

            val cnonceBytes = ByteArray(8)
            SecureRandom().nextBytes(cnonceBytes)
            val cnonce = cnonceBytes.joinToString("") { b -> String.format(Locale.US, "%02x", b.toInt() and 0xff) }

            val baseHa1 = hashHex("$username:$realm:$password")
            val ha1 = if (algorithm.endsWith("-sess", ignoreCase = true)) {
                hashHex("$baseHa1:$nonce:$cnonce")
            } else {
                baseHa1
            }
            val ha2 = hashHex("$method:$uriPath")

            val qopTokens = qopRaw?.split(',')?.map { it.trim().lowercase(Locale.US) }.orEmpty()
            val selectedQop = when {
                qopTokens.contains("auth") -> "auth"
                else -> null
            }

            val nc = String.format(Locale.US, "%08x", ncCount)
            val responseHash = if (selectedQop != null) {
                hashHex("$ha1:$nonce:$nc:$cnonce:$selectedQop:$ha2")
            } else {
                hashHex("$ha1:$nonce:$ha2")
            }

            return buildString {
                append("Digest ")
                append("username=\"").append(username).append("\", ")
                append("realm=\"").append(realm).append("\", ")
                append("nonce=\"").append(nonce).append("\", ")
                append("uri=\"").append(uriPath).append("\", ")
                if (!algorithm.isNullOrBlank()) {
                    append("algorithm=").append(algorithm).append(", ")
                }
                if (selectedQop != null) {
                    append("qop=").append(selectedQop).append(", ")
                    append("nc=").append(nc).append(", ")
                    append("cnonce=\"").append(cnonce).append("\", ")
                }
                if (!opaque.isNullOrBlank()) {
                    append("opaque=\"").append(opaque).append("\", ")
                }
                append("response=\"").append(responseHash).append('"')
            }
        }

        private fun isLocalOrPrivateHost(host: String): Boolean {
            if (host.equals("localhost", ignoreCase = true) || host.endsWith(".local", ignoreCase = true)) {
                return true
            }
            return runCatching {
                val addr = InetAddress.getByName(host)
                addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
            }.getOrDefault(false)
        }

        private fun shouldForwardAuthOnRedirect(initialUrl: HttpUrl?, nextUrl: HttpUrl): Boolean {
            if (initialUrl == null) return true
            if (initialUrl.host.equals(nextUrl.host, ignoreCase = true)) return true
            return isLocalOrPrivateHost(initialUrl.host) && isLocalOrPrivateHost(nextUrl.host)
        }

        private fun summarizeResponseForLog(
            response: Response,
            bodySnippet: String? = null
        ): String {
            val parts = mutableListOf<String>()
            parts.add("url=${response.request.url}")
            response.header("Server")?.takeIf { it.isNotBlank() }?.let { parts.add("server=$it") }
            response.header("X-Powered-By")?.takeIf { it.isNotBlank() }?.let { parts.add("poweredBy=$it") }
            response.header("Content-Type")?.takeIf { it.isNotBlank() }?.let { parts.add("contentType=$it") }
            response.header("Via")?.takeIf { it.isNotBlank() }?.let { parts.add("via=$it") }
            response.header("Location")?.takeIf { it.isNotBlank() }?.let { parts.add("location=$it") }
            response.header("DAV")?.takeIf { it.isNotBlank() }?.let { parts.add("dav=$it") }
            response.header("Allow")?.takeIf { it.isNotBlank() }?.let { parts.add("allow=$it") }
            response.header("WWW-Authenticate")?.takeIf { it.isNotBlank() }?.let { hdr ->
                val scheme = hdr.substringBefore(' ').trim()
                parts.add("wwwAuth=$scheme")
            }
            val cleanedSnippet = bodySnippet
                ?.replace(Regex("""<[^>]+>"""), " ")
                ?.replace(Regex("""\s+"""), " ")
                ?.trim()
                ?.take(160)
            if (!cleanedSnippet.isNullOrBlank()) {
                parts.add("body=\"${DiagnosticLogStore.sanitize(cleanedSnippet)}\"")
            }
            return parts.joinToString(", ")
        }
    }

    private fun getClientForConfig(config: WebDavConfig, targetUrl: String = config.serverUrl): OkHttpClient {
        val builder = baseOkHttpClient.newBuilder()

        if (config.useProxy && config.proxyUrl.isNotBlank()) {
            try {
                val formatted = normalizeUrl(config.proxyUrl)
                val httpProxy = formatted.toHttpUrlOrNull()
                val host = httpProxy?.host ?: URI(formatted).host ?: "192.168.1.116"
                val port = httpProxy?.port ?: URI(formatted).port.takeIf { it != -1 } ?: 94
                builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port)))

                val proxyUser = httpProxy?.username?.takeIf { it.isNotBlank() } ?: config.username.trim()
                val proxyPass = if (httpProxy?.username?.isNotBlank() == true) httpProxy.password else config.password
                if (proxyUser.isNotEmpty() || proxyPass.isNotEmpty()) {
                    val proxyBasic = Credentials.basic(proxyUser, proxyPass, Charsets.UTF_8)
                    builder.proxyAuthenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") == proxyBasic) {
                            return@proxyAuthenticator null
                        }
                        response.request.newBuilder()
                            .header("Proxy-Authorization", proxyBasic)
                            .build()
                    }
                }
            } catch (_: Exception) {
                // Keep direct client if proxy URL is malformed
            }
        }

        val basicAuthHeader = buildBasicAuthHeader(config)
        val effectiveUser = config.username.trim()
        if (basicAuthHeader != null) {
            val allowedHosts = listOf(targetUrl, config.serverUrl, config.doneUrl)
                .mapNotNull { candidate ->
                    val norm = normalizeUrl(candidate)
                    norm.toHttpUrlOrNull()?.host?.lowercase()
                        ?: runCatching { URI(norm).host?.lowercase() }.getOrNull()
                }
                .toSet()
            builder.addNetworkInterceptor { chain ->
                val req = chain.request()
                val reqHost = req.url.host.lowercase()
                val sameHost = allowedHosts.isEmpty() || allowedHosts.contains(reqHost)
                val updatedReq = if (sameHost && req.header("Authorization") == null) {
                    req.newBuilder().header("Authorization", basicAuthHeader).build()
                } else {
                    req
                }
                chain.proceed(updatedReq)
            }
            builder.authenticator { _, response ->
                var priorCount = 1
                var prior = response.priorResponse
                while (prior != null) {
                    priorCount++
                    prior = prior.priorResponse
                }
                if (priorCount >= 3) return@authenticator null

                val challenges = response.challenges()
                val digestChallenge = challenges.firstOrNull { it.scheme.equals("Digest", ignoreCase = true) }
                if (digestChallenge != null) {
                    val uriPath = response.request.url.encodedPath +
                        (response.request.url.encodedQuery?.let { "?$it" } ?: "")
                    val digestHeader = buildDigestAuthHeader(
                        challenge = digestChallenge,
                        method = response.request.method,
                        uriPath = uriPath,
                        username = effectiveUser,
                        password = config.password,
                        ncCount = priorCount
                    )
                    if (digestHeader != null && response.request.header("Authorization") != digestHeader) {
                        return@authenticator response.request.newBuilder()
                            .header("Authorization", digestHeader)
                            .build()
                    }
                }

                val alreadyTriedUtf8Basic = response.request.header("Authorization") == basicAuthHeader
                val isoBasicAuthHeader = Credentials.basic(effectiveUser, config.password, Charsets.ISO_8859_1)
                val alreadyTriedIsoBasic = response.request.header("Authorization") == isoBasicAuthHeader
                when {
                    !alreadyTriedUtf8Basic && !alreadyTriedIsoBasic -> {
                        response.request.newBuilder()
                            .header("Authorization", basicAuthHeader)
                            .build()
                    }
                    alreadyTriedUtf8Basic && isoBasicAuthHeader != basicAuthHeader && !alreadyTriedIsoBasic -> {
                        response.request.newBuilder()
                            .header("Authorization", isoBasicAuthHeader)
                            .build()
                    }
                    else -> null
                }
            }
        }

        return builder.build()
    }

    private fun buildBasicAuthHeader(config: WebDavConfig): String? {
        val user = config.username.trim()
        if (user.isEmpty() && config.password.isEmpty()) return null
        return Credentials.basic(user, config.password, Charsets.UTF_8)
    }

    private fun executeFollowingMethodRedirects(
        client: OkHttpClient,
        initialUrl: String,
        method: String,
        bodyFactory: (() -> RequestBody?)?,
        config: WebDavConfig,
        extraHeaders: Map<String, String> = emptyMap()
    ): Response {
        var currentUrl = initialUrl
        val initialParsed = initialUrl.toHttpUrlOrNull()
        val authHeader = buildBasicAuthHeader(config)
        val noRedirectClient = client.newBuilder().followRedirects(false).followSslRedirects(false).build()

        for (hop in 0..MAX_MANUAL_REDIRECTS) {
            val currentParsed = currentUrl.toHttpUrlOrNull()
            val builder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "*/*")
                .method(method, bodyFactory?.invoke())
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            if (authHeader != null && (hop == 0 || (currentParsed != null && shouldForwardAuthOnRedirect(initialParsed, currentParsed)))) {
                builder.header("Authorization", authHeader)
            }

            val response = noRedirectClient.newCall(builder.build()).execute()
            val isRedirect = response.code in setOf(301, 302, 303, 307, 308)
            val location = response.header("Location")
            if (isRedirect && !location.isNullOrBlank() && hop < MAX_MANUAL_REDIRECTS) {
                val resolvedNext = response.request.url.resolve(location)?.toString()
                response.close()
                if (resolvedNext != null && resolvedNext != currentUrl) {
                    currentUrl = resolvedNext
                    continue
                }
            }
            return response
        }
        throw IOException("Demasiadas redirecciones HTTP en $method")
    }

    suspend fun get(url: String, config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            if (targetUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL de servidor WebDAV vacía"))
            }
            val client = getClientForConfig(config, targetUrl)
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "GET",
                bodyFactory = null,
                config = config
            ).use { response ->
                if (!response.isSuccessful) {
                    val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    if (DiagnosticLogger.isEnabled()) {
                        val snippet = runCatching { response.peekBody(512).string() }.getOrNull()
                        val meta = summarizeResponseForLog(response, snippet)
                        DiagnosticLogger.logWarning("WebDavClient", "GET falló (${response.code}) -> $meta", err)
                    }
                    return@withContext Result.failure(err)
                }
                val body = response.body?.string() ?: ""
                Result.success(body)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error de red en GET", e)
            Result.failure(e)
        }
    }

    suspend fun getFile(url: String, destFile: File, config: WebDavConfig): Result<File> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            if (targetUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL vacía"))
            }
            val client = getClientForConfig(config, targetUrl)
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "GET",
                bodyFactory = null,
                config = config
            ).use { response ->
                if (!response.isSuccessful) {
                    val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    DiagnosticLogger.logWarning(
                        "WebDavClient",
                        "GET archivo falló (${response.code}) -> ${summarizeResponseForLog(response)}",
                        err
                    )
                    return@withContext Result.failure(err)
                }
                val bodyStream = response.body?.byteStream()
                    ?: return@withContext Result.failure(IOException("Respuesta vacía"))
                destFile.parentFile?.let { parent ->
                    if (!parent.exists()) parent.mkdirs()
                }
                val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
                tempFile.outputStream().use { out ->
                    bodyStream.copyTo(out)
                }
                if (tempFile.length() <= 0L) {
                    runCatching { tempFile.delete() }
                    return@withContext Result.failure(IOException("Archivo descargado vacío"))
                }
                if (destFile.exists()) {
                    runCatching { destFile.delete() }
                }
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    runCatching { tempFile.delete() }
                }
                Result.success(destFile)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error descargando archivo desde WebDAV", e)
            Result.failure(e)
        }
    }

    suspend fun put(url: String, content: String, config: WebDavConfig): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            val client = getClientForConfig(config, targetUrl)
            val mediaType = "text/plain; charset=utf-8".toMediaType()
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "PUT",
                bodyFactory = { content.toRequestBody(mediaType) },
                config = config
            ).use { response ->
                if (!response.isSuccessful) {
                    val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    val snippet = runCatching { response.peekBody(512).string() }.getOrNull()
                    val meta = summarizeResponseForLog(response, snippet)
                    DiagnosticLogger.logWarning("WebDavClient", "PUT falló (${response.code}) -> $meta", err)
                    return@withContext Result.failure(err)
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error de red en PUT", e)
            Result.failure(e)
        }
    }

    suspend fun ensureDirectory(dirUrl: String, config: WebDavConfig): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rawNormalized = normalizeUrl(dirUrl)
            if (rawNormalized.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL de directorio vacía"))
            }
            val withSlash = if (rawNormalized.endsWith("/")) rawNormalized else "$rawNormalized/"
            val withoutSlash = rawNormalized.trimEnd('/')
            val client = getClientForConfig(config, withSlash)

            val firstRes = executeMkcol(client, withSlash, config)
            if (firstRes.isSuccess) return@withContext firstRes

            val firstErr = firstRes.exceptionOrNull()
            // Some HTTP WebDAV servers reject trailing slash on MKCOL with 400/404; retry once without slash
            if (firstErr is HttpStatusException &&
                (firstErr.code == 400 || firstErr.code == 404) &&
                withoutSlash.isNotEmpty() &&
                withoutSlash != withSlash
            ) {
                val secondRes = executeMkcol(client, withoutSlash, config)
                if (secondRes.isSuccess) return@withContext secondRes
            }

            // If MKCOL returned 403/501/etc., check via PROPFIND Depth:0 if collection already exists
            if (firstErr is HttpStatusException && (firstErr.code == 403 || firstErr.code == 501)) {
                val existsCheck = isDirectoryCollection(withSlash, config)
                if (existsCheck.getOrDefault(false)) {
                    return@withContext Result.success(true)
                }
            }

            firstRes
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error en ensureDirectory", e)
            Result.failure(e)
        }
    }

    private fun executeMkcol(client: OkHttpClient, targetUrl: String, config: WebDavConfig): Result<Boolean> {
        return executeFollowingMethodRedirects(
            client = client,
            initialUrl = targetUrl,
            method = "MKCOL",
            bodyFactory = { ByteArray(0).toRequestBody(null) },
            config = config
        ).use { response ->
            // RFC 4918: 201 Created = created; 405 Method Not Allowed = collection already exists
            if (response.isSuccessful || response.code == 405) {
                Result.success(true)
            } else {
                val err = HttpStatusException(response.code, "MKCOL HTTP ${response.code}: ${response.message}")
                if (DiagnosticLogger.isEnabled()) {
                    val snippet = runCatching { response.peekBody(512).string() }.getOrNull()
                    val meta = summarizeResponseForLog(response, snippet)
                    DiagnosticLogger.logWarning("WebDavClient", "MKCOL falló (${response.code}) -> $meta", err)
                }
                Result.failure(err)
            }
        }
    }

    /**
     * Ensures [dirUrl] exists, creating missing parent collections if the server replies 404/409.
     */
    suspend fun ensureDirectoryHierarchy(dirUrl: String, config: WebDavConfig): Result<Boolean> {
        val direct = ensureDirectory(dirUrl, config)
        if (direct.isSuccess) return direct
        val err = direct.exceptionOrNull()
        if (err !is HttpStatusException || (err.code != 409 && err.code != 404)) {
            return direct
        }

        val normalized = normalizeUrl(dirUrl)
        val parsedHttp = normalized.toHttpUrlOrNull()
        val schemeHost: String
        val segments: List<String>
        if (parsedHttp != null) {
            val defaultPort = HttpUrl.defaultPort(parsedHttp.scheme)
            val portPart = if (parsedHttp.port == defaultPort) "" else ":${parsedHttp.port}"
            schemeHost = "${parsedHttp.scheme}://${parsedHttp.host}$portPart"
            segments = parsedHttp.pathSegments.filter { it.isNotEmpty() }
        } else {
            val parsed = runCatching { URI(normalized) }.getOrNull() ?: return direct
            schemeHost = buildString {
                append(parsed.scheme ?: return direct)
                append("://")
                append(parsed.authority ?: return direct)
            }
            segments = (parsed.rawPath ?: "").split('/').filter { it.isNotEmpty() }
        }
        if (segments.size <= 1) return direct

        var built = schemeHost
        var anyParentOk = false
        for (seg in segments.dropLast(1)) {
            built = "$built/$seg"
            val stepRes = ensureDirectory("$built/", config)
            if (stepRes.isSuccess) {
                anyParentOk = true
            }
            val stepErr = stepRes.exceptionOrNull()
            if (stepErr is HttpStatusException && (stepErr.code == 401 || stepErr.code == 403)) {
                return stepRes
            }
        }
        return if (anyParentOk) ensureDirectory(dirUrl, config) else direct
    }

    /**
     * Checks via PROPFIND Depth: 0 whether [url] exists on the server and is a WebDAV directory/collection.
     */
    suspend fun isDirectoryCollection(url: String, config: WebDavConfig): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            if (targetUrl.isEmpty()) return@withContext Result.success(false)
            val client = getClientForConfig(config, targetUrl)
            val mediaType = "text/xml; charset=utf-8".toMediaType()
            val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:resourcetype/></D:prop></D:propfind>"""
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "PROPFIND",
                bodyFactory = { propfindXml.toRequestBody(mediaType) },
                config = config,
                extraHeaders = mapOf("Depth" to "0")
            ).use { response ->
                when {
                    response.code == 401 || response.code == 403 -> {
                        val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                        DiagnosticLogger.logWarning("WebDavClient", "PROPFIND Depth:0 (${response.code}) -> ${summarizeResponseForLog(response)}", err)
                        Result.failure(err)
                    }
                    response.code == 404 -> {
                        if (DiagnosticLogger.isEnabled()) {
                            DiagnosticLogger.logWarning("WebDavClient", "PROPFIND Depth:0 (404) -> ${summarizeResponseForLog(response)}")
                        }
                        Result.success(false)
                    }
                    response.isSuccessful -> {
                        val xml = response.body?.string().orEmpty()
                        val isCollection = xml.contains("collection", ignoreCase = true) ||
                            response.request.url.encodedPath.endsWith("/")
                        Result.success(isCollection)
                    }
                    else -> {
                        if (DiagnosticLogger.isEnabled()) {
                            DiagnosticLogger.logWarning("WebDavClient", "PROPFIND Depth:0 (${response.code}) -> ${summarizeResponseForLog(response)}")
                        }
                        Result.success(false)
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun putFile(
        url: String,
        file: File,
        contentType: String = "audio/mp4",
        config: WebDavConfig
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists() || file.length() <= 0L) {
                return@withContext Result.failure(IOException("El archivo local no existe o está vacío"))
            }
            val targetUrl = normalizeUrl(url)
            val client = getClientForConfig(config, targetUrl)
            val media = contentType.toMediaType()
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "PUT",
                bodyFactory = { file.asRequestBody(media) },
                config = config
            ).use { response ->
                if (!response.isSuccessful) {
                    val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    val snippet = runCatching { response.peekBody(512).string() }.getOrNull()
                    DiagnosticLogger.logWarning("WebDavClient", "PUT archivo falló (${response.code}) -> ${summarizeResponseForLog(response, snippet)}", err)
                    return@withContext Result.failure(err)
                }
                Result.success(true)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error subiendo archivo a WebDAV", e)
            Result.failure(e)
        }
    }

    suspend fun propfind(url: String, config: WebDavConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            val client = getClientForConfig(config, targetUrl)
            val mediaType = "text/xml; charset=utf-8".toMediaType()
            val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/></D:prop></D:propfind>"""
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "PROPFIND",
                bodyFactory = { propfindXml.toRequestBody(mediaType) },
                config = config,
                extraHeaders = mapOf("Depth" to "1")
            ).use { response ->
                if (!response.isSuccessful) {
                    val err = HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    if (DiagnosticLogger.isEnabled()) {
                        DiagnosticLogger.logWarning("WebDavClient", "PROPFIND Depth:1 falló (${response.code}) -> ${summarizeResponseForLog(response)}", err)
                    }
                    return@withContext Result.failure(err)
                }
                val xml = response.body?.string() ?: ""
                val files = WebDavXmlParser.parseFileList(xml)
                Result.success(files)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error en PROPFIND", e)
            Result.failure(e)
        }
    }

    suspend fun propfindResources(dirUrl: String, config: WebDavConfig): Result<List<WebDavResource>> = withContext(Dispatchers.IO) {
        try {
            val rawNormalized = normalizeUrl(dirUrl)
            if (rawNormalized.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL de WebDAV vacía"))
            }
            val targetUrl = if (rawNormalized.endsWith("/")) rawNormalized else "$rawNormalized/"
            val client = getClientForConfig(config, targetUrl)
            val mediaType = "text/xml; charset=utf-8".toMediaType()
            val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/><D:resourcetype/><D:getcontentlength/></D:prop></D:propfind>"""
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "PROPFIND",
                bodyFactory = { propfindXml.toRequestBody(mediaType) },
                config = config,
                extraHeaders = mapOf("Depth" to "1")
            ).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}"))
                }
                val xml = response.body?.string() ?: ""
                val resources = WebDavXmlParser.parseResources(xml, targetUrl)
                Result.success(resources)
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error en PROPFIND de recursos", e)
            Result.failure(e)
        }
    }

    suspend fun listFilesByExtensions(
        dirUrl: String,
        extensions: List<String>,
        config: WebDavConfig
    ): Result<List<WebDavResource>> {
        val normalizedExts = extensions.map { it.trim().lowercase().removePrefix(".") }.filter { it.isNotEmpty() }
        val rawDir = normalizeUrl(dirUrl).let { if (it.endsWith("/")) it else "$it/" }
        return propfindResources(rawDir, config).map { resources ->
            resources.filter { res ->
                !res.isDirectory && normalizedExts.any { ext ->
                    res.name.lowercase().endsWith(".$ext")
                }
            }.map { res ->
                res.copy(href = resolveChildUrl(rawDir, res))
            }
        }
    }

    suspend fun listSubdirectories(
        rootUrl: String,
        config: WebDavConfig
    ): Result<List<WebDavResource>> {
        val rawRoot = normalizeUrl(rootUrl).let { if (it.endsWith("/")) it else "$it/" }
        return propfindResources(rawRoot, config).map { resources ->
            resources.filter { it.isDirectory }.map { res ->
                val resolved = resolveChildUrl(rawRoot, res)
                res.copy(href = if (resolved.endsWith("/")) resolved else "$resolved/")
            }
        }
    }

    suspend fun listAllFilesInDirectory(
        dirUrl: String,
        config: WebDavConfig
    ): Result<List<WebDavResource>> {
        val rawDir = normalizeUrl(dirUrl).let { if (it.endsWith("/")) it else "$it/" }
        val result = propfindResources(rawDir, config)
        if (result.isFailure) return result
        val collected = mutableListOf<WebDavResource>()
        val entries = result.getOrThrow()
        for (entry in entries) {
            if (!entry.isDirectory) {
                collected.add(entry.copy(href = resolveChildUrl(rawDir, entry)))
            } else {
                val subDirUrl = resolveChildUrl(rawDir, entry).let { if (it.endsWith("/")) it else "$it/" }
                val nested = listAllFilesInDirectory(subDirUrl, config).getOrNull().orEmpty()
                nested.forEach { child ->
                    collected.add(child.copy(name = "${entry.name}/${child.name}"))
                }
            }
        }
        return Result.success(collected)
    }

    private fun resolveChildUrl(parentDirUrl: String, resource: WebDavResource): String {
        val href = resource.href.trim()
        if (href.startsWith("http://", ignoreCase = true) || href.startsWith("https://", ignoreCase = true)) {
            return href
        }
        val parentHttp = parentDirUrl.toHttpUrlOrNull()
        if (parentHttp != null && href.startsWith("/")) {
            val defaultPort = HttpUrl.defaultPort(parentHttp.scheme)
            val portPart = if (parentHttp.port == defaultPort) "" else ":${parentHttp.port}"
            return "${parentHttp.scheme}://${parentHttp.host}$portPart$href"
        }
        val parentUri = runCatching { URI(parentDirUrl) }.getOrNull()
        if (parentUri != null && href.startsWith("/")) {
            val base = buildString {
                append(parentUri.scheme)
                append("://")
                append(parentUri.authority)
            }
            return "$base$href"
        }
        val baseDir = if (parentDirUrl.endsWith("/")) parentDirUrl else "$parentDirUrl/"
        val encodedName = resource.name.trimStart('/')
        return "$baseDir$encodedName"
    }

    suspend fun downloadToFileWithProgress(
        url: String,
        destFile: File,
        config: WebDavConfig,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetUrl = normalizeUrl(url)
        if (targetUrl.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("URL de descarga vacía"))
        }
        val tempFile = File(destFile.parentFile, "${destFile.name}.download.tmp")
        try {
            if (isCancelled()) {
                return@withContext Result.failure(java.util.concurrent.CancellationException("Descarga cancelada"))
            }
            val downloadClient = getClientForConfig(config, targetUrl)
                .newBuilder()
                .readTimeout(120, TimeUnit.SECONDS)
                .build()

            executeFollowingMethodRedirects(
                client = downloadClient,
                initialUrl = targetUrl,
                method = "GET",
                bodyFactory = null,
                config = config
            ).use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        HttpStatusException(response.code, "HTTP ${response.code}: ${response.message}")
                    )
                }
                val body = response.body
                    ?: return@withContext Result.failure(IOException("Respuesta vacía"))
                val totalBytes = body.contentLength().coerceAtLeast(0L)
                destFile.parentFile?.let { parent ->
                    if (!parent.exists()) parent.mkdirs()
                }
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    tempFile.outputStream().use { out ->
                        while (true) {
                            if (isCancelled()) {
                                throw java.util.concurrent.CancellationException("Descarga cancelada")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, totalBytes)
                        }
                    }
                }
                if (tempFile.length() <= 0L) {
                    runCatching { tempFile.delete() }
                    return@withContext Result.failure(IOException("Archivo descargado vacío"))
                }
                if (destFile.exists()) {
                    runCatching { destFile.delete() }
                }
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    runCatching { tempFile.delete() }
                }
                Result.success(destFile)
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            if (e !is java.util.concurrent.CancellationException) {
                DiagnosticLogger.logError("WebDavClient", "Error descargando recurso STT/WebDAV", e)
            }
            Result.failure(e)
        }
    }

    suspend fun exists(url: String, config: WebDavConfig): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            if (targetUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL vacía"))
            }
            val client = getClientForConfig(config, targetUrl)
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "HEAD",
                bodyFactory = null,
                config = config
            ).use { response ->
                when {
                    response.isSuccessful -> Result.success(true)
                    response.code == 404 || response.code == 410 -> Result.success(false)
                    else -> Result.failure(HttpStatusException(response.code, "HEAD HTTP ${response.code}: ${response.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun delete(url: String, config: WebDavConfig): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val targetUrl = normalizeUrl(url)
            if (targetUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("URL vacía"))
            }
            val client = getClientForConfig(config, targetUrl)
            executeFollowingMethodRedirects(
                client = client,
                initialUrl = targetUrl,
                method = "DELETE",
                bodyFactory = null,
                config = config
            ).use { response ->
                // 2xx = deleted, 404/410 = already absent on server
                if (response.isSuccessful || response.code == 404 || response.code == 410) {
                    Result.success(true)
                } else {
                    val err = HttpStatusException(response.code, "DELETE HTTP ${response.code}: ${response.message}")
                    DiagnosticLogger.logWarning("WebDavClient", "DELETE falló (${response.code}) -> ${summarizeResponseForLog(response)}", err)
                    Result.failure(err)
                }
            }
        } catch (e: Exception) {
            DiagnosticLogger.logError("WebDavClient", "Error en DELETE", e)
            Result.failure(e)
        }
    }

    private data class ProbeSnapshot(
        val statusCode: Int?,
        val serverHeader: String? = null,
        val poweredByHeader: String? = null,
        val contentType: String? = null,
        val isExpressNotFound: Boolean = false,
        val parentPropfindCode: Int? = null
    )

    private fun probeEndpoint(url: String, cfg: WebDavConfig, checkParentPropfind: Boolean = false): ProbeSnapshot {
        val norm = normalizeUrl(url)
        if (norm.isEmpty()) return ProbeSnapshot(statusCode = null)
        val probeClient = getClientForConfig(cfg, norm).newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .build()

        val getRes = runCatching {
            executeFollowingMethodRedirects(
                client = probeClient,
                initialUrl = norm,
                method = "GET",
                bodyFactory = null,
                config = cfg
            ).use { resp ->
                val snippet = runCatching { resp.peekBody(512).string() }.getOrNull().orEmpty()
                val poweredBy = resp.header("X-Powered-By")?.takeIf { it.isNotBlank() }
                val isExpress = (poweredBy?.contains("Express", ignoreCase = true) == true) ||
                    (resp.code == 404 && snippet.contains("Cannot GET ", ignoreCase = true))
                ProbeSnapshot(
                    statusCode = resp.code,
                    serverHeader = resp.header("Server")?.takeIf { it.isNotBlank() },
                    poweredByHeader = poweredBy,
                    contentType = resp.header("Content-Type")?.takeIf { it.isNotBlank() },
                    isExpressNotFound = isExpress
                )
            }
        }.getOrElse {
            return ProbeSnapshot(statusCode = null)
        }

        if (!checkParentPropfind || getRes.statusCode != 404 || getRes.isExpressNotFound) {
            return getRes
        }

        val parentDir = norm.substringBeforeLast('/') + "/"
        val propfindXml = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:resourcetype/></D:prop></D:propfind>"""
        val mediaType = "text/xml; charset=utf-8".toMediaType()
        val propCode = runCatching {
            executeFollowingMethodRedirects(
                client = probeClient,
                initialUrl = parentDir,
                method = "PROPFIND",
                bodyFactory = { propfindXml.toRequestBody(mediaType) },
                config = cfg,
                extraHeaders = mapOf("Depth" to "0")
            ).use { it.code }
        }.getOrNull()

        return getRes.copy(parentPropfindCode = propCode)
    }

    private fun isEndpointUsable(snap: ProbeSnapshot): Boolean {
        val code = snap.statusCode ?: return false
        if (code in 200..299 || code == 401 || code == 403) return true
        return code == 404 && !snap.isExpressNotFound && snap.parentPropfindCode in listOf(200, 207, 401, 403)
    }

    private fun baseUrlOf(httpUrl: HttpUrl): String {
        val defaultPort = HttpUrl.defaultPort(httpUrl.scheme)
        val portPart = if (httpUrl.port == defaultPort) "" else ":${httpUrl.port}"
        return "${httpUrl.scheme}://${httpUrl.host}$portPart"
    }

    suspend fun diagnoseConnection404(config: WebDavConfig): Connection404Diagnosis = withContext(Dispatchers.IO) {
        val targetUrl = resolveTodoFileUrl(config.serverUrl)
        val directSnap = probeEndpoint(targetUrl, config, checkParentPropfind = true)

        var workingProxyConfig: WebDavConfig? = null
        var proxyStatusCode: Int? = null
        var suggestedTodoUrl: String? = null
        var suggestedDoneUrl: String? = null
        var suggestedUseProxy: Boolean? = null

        // Probe A: Retry via configured HTTP Proxy (:94) if currently disabled
        if (!config.useProxy && config.proxyUrl.isNotBlank()) {
            val proxyCfg = config.copy(useProxy = true)
            val proxySnap = probeEndpoint(targetUrl, proxyCfg, checkParentPropfind = true)
            proxyStatusCode = proxySnap.statusCode
            if (isEndpointUsable(proxySnap)) {
                workingProxyConfig = proxyCfg
                suggestedUseProxy = true
            }
        }

        // Probe B: Check if Proxy URL host:port actually serves WebDAV directly (e.g. http://192.168.1.116:94/...)
        val todoHttp = targetUrl.toHttpUrlOrNull()
        val proxyHttp = if (config.proxyUrl.isNotBlank()) normalizeUrl(config.proxyUrl).toHttpUrlOrNull() else null
        if (workingProxyConfig == null && todoHttp != null && proxyHttp != null &&
            (proxyHttp.host != todoHttp.host || proxyHttp.port != todoHttp.port)
        ) {
            val proxyBase = baseUrlOf(proxyHttp)
            val origPath = todoHttp.encodedPath.ifBlank { "/todo.txt" }
            val candidates = linkedSetOf<String>()
            candidates.add("$proxyBase$origPath")
            if (origPath.startsWith("/dav/", ignoreCase = true)) {
                candidates.add("$proxyBase${origPath.removePrefix("/dav")}")
            }
            val fileName = origPath.substringAfterLast('/').ifBlank { "todo.txt" }
            candidates.add("$proxyBase/$fileName")

            val directNoProxy = config.copy(useProxy = false)
            for (cand in candidates) {
                val candSnap = probeEndpoint(cand, directNoProxy, checkParentPropfind = true)
                if (isEndpointUsable(candSnap)) {
                    suggestedTodoUrl = cand
                    suggestedDoneUrl = resolveSiblingFileUrl(cand, "done.txt")
                    suggestedUseProxy = false
                    break
                }
            }
        }

        // Probe C: Alternate paths on original host:port (e.g., removing /dav prefix)
        if (workingProxyConfig == null && suggestedTodoUrl == null && todoHttp != null) {
            val origBase = baseUrlOf(todoHttp)
            val origPath = todoHttp.encodedPath
            if (origPath.startsWith("/dav/", ignoreCase = true)) {
                val withoutDav = "$origBase${origPath.removePrefix("/dav")}"
                val altSnap = probeEndpoint(withoutDav, config, checkParentPropfind = true)
                if (isEndpointUsable(altSnap)) {
                    suggestedTodoUrl = withoutDav
                    suggestedDoneUrl = resolveSiblingFileUrl(withoutDav, "done.txt")
                    suggestedUseProxy = config.useProxy
                }
            }
        }

        val summary = buildString {
            when {
                workingProxyConfig != null -> {
                    append("El servidor directo respondió 404, pero el proxy (${config.proxyUrl}) sí alcanzó el servicio WebDAV (HTTP ${proxyStatusCode ?: "?"}).")
                }
                suggestedTodoUrl != null -> {
                    append("Se detectó un servicio WebDAV activo en $suggestedTodoUrl mientras $targetUrl respondió HTTP ${directSnap.statusCode ?: "?"}.")
                }
                directSnap.isExpressNotFound -> {
                    append("El servidor en $targetUrl respondió 404 desde Express.js (sin ruta WebDAV en esa URL/puerto). ")
                    if (config.proxyUrl.isNotBlank() && !config.useProxy) {
                        append("Prueba activar el Proxy (:94) o usar el puerto donde corre WebDAV en la URL.")
                    } else {
                        append("Verifica el puerto y la ruta WebDAV configurados en tu servidor (p. ej. puerto del servicio WebDAV o ruta sin/con /dav).")
                    }
                }
                else -> {
                    append("El servidor respondió HTTP ${directSnap.statusCode ?: "?"} en $targetUrl. Revisa la URL, ruta de carpeta o si requiere Proxy (:94).")
                }
            }
        }

        DiagnosticLogger.logInfo(
            "WebDavDiag",
            "diag original=$targetUrl directCode=${directSnap.statusCode} poweredBy=${directSnap.poweredByHeader ?: "-"} express404=${directSnap.isExpressNotFound} proxyCode=${proxyStatusCode ?: "-"} workingProxy=${workingProxyConfig != null} suggestedUrl=${suggestedTodoUrl ?: "-"}"
        )

        Connection404Diagnosis(
            originalUrl = targetUrl,
            directStatusCode = directSnap.statusCode,
            directServerHeader = directSnap.serverHeader,
            directPoweredBy = directSnap.poweredByHeader,
            directContentType = directSnap.contentType,
            isExpressNotFound = directSnap.isExpressNotFound,
            workingProxyConfig = workingProxyConfig,
            proxyStatusCode = proxyStatusCode,
            suggestedTodoUrl = suggestedTodoUrl,
            suggestedDoneUrl = suggestedDoneUrl,
            suggestedUseProxy = suggestedUseProxy,
            summaryMessage = summary
        )
    }
}
