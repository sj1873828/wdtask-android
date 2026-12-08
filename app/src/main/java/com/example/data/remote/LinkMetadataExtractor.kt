package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ExtractedLinkMetadata(
    val url: String,
    val title: String? = null,
    val faviconUrl: String? = null,
    val imageUrl: String? = null
)

/**
 * Lightweight metadata extractor using OkHttp (and YouTube oEmbed when applicable)
 * to obtain page title, favicon, and preview image/thumbnail from URLs.
 */
class LinkMetadataExtractor(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    suspend fun extract(
        rawUrl: String,
        extractFavicon: Boolean = true,
        extractImage: Boolean = true
    ): ExtractedLinkMetadata = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host

        val ytVideoId = extractYouTubeVideoId(url)
        val fallbackFavicon = when {
            !extractFavicon -> null
            ytVideoId != null -> "https://www.google.com/s2/favicons?domain=youtube.com&sz=64"
            !host.isNullOrBlank() -> "https://www.google.com/s2/favicons?domain=$host&sz=64"
            else -> null
        }

        // If the URL points directly to an image file
        if (url.matches(Regex("""^https?://\S+\.(?:png|jpg|jpeg|gif|webp|bmp|svg)(\?\S*)?$""", RegexOption.IGNORE_CASE))) {
            return@withContext ExtractedLinkMetadata(
                url = url,
                faviconUrl = fallbackFavicon,
                imageUrl = if (extractImage) url else null
            )
        }

        var pageTitle: String? = null
        var htmlFavicon: String? = null
        var htmlImage: String? = null

        // Dedicated YouTube extraction via public oEmbed + guaranteed ytimg thumbnail fallback
        if (ytVideoId != null) {
            val ytMeta = fetchYouTubeOEmbed(ytVideoId)
            if (ytMeta != null) {
                pageTitle = ytMeta.first
                if (extractImage) {
                    htmlImage = ytMeta.second
                }
            }
            if (extractImage && htmlImage.isNullOrBlank()) {
                htmlImage = "https://i.ytimg.com/vi/$ytVideoId/hqdefault.jpg"
            }
        }

        // General HTML metadata fetch (also acts as fallback for YouTube title if oEmbed failed)
        if (pageTitle.isNullOrBlank() || (extractImage && htmlImage.isNullOrBlank()) || extractFavicon) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/*,*/*;q=0.8")
                    .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val contentType = response.header("Content-Type")?.lowercase() ?: ""
                        if (contentType.startsWith("image/")) {
                            return@withContext ExtractedLinkMetadata(
                                url = url,
                                title = pageTitle,
                                faviconUrl = fallbackFavicon,
                                imageUrl = if (extractImage) url else null
                            )
                        }
                        if (contentType.contains("html") || contentType.isEmpty()) {
                            val source = response.body?.source()
                            val html = if (source != null) {
                                source.request(260_000L)
                                source.buffer.clone().readUtf8()
                            } else ""

                            if (html.isNotBlank()) {
                                if (pageTitle.isNullOrBlank()) {
                                    val candidateTitle = (extractMetaContent(html, "og:title")
                                        ?: extractMetaContent(html, "twitter:title")
                                        ?: extractHtmlTitle(html))
                                        ?.let { decodeHtmlEntities(it).trim() }
                                        ?.takeIf { it.isNotBlank() }

                                    val isConsentWall = candidateTitle != null && (
                                        candidateTitle.contains("Before you continue to", ignoreCase = true) ||
                                            candidateTitle.contains("Antes de ir a YouTube", ignoreCase = true) ||
                                            candidateTitle.equals("YouTube", ignoreCase = true)
                                        )
                                    if (!isConsentWall) {
                                        pageTitle = candidateTitle
                                    }
                                }

                                if (extractImage && htmlImage.isNullOrBlank()) {
                                    val rawImg = extractMetaContent(html, "og:image:secure_url")
                                        ?: extractMetaContent(html, "og:image")
                                        ?: extractMetaContent(html, "twitter:image:src")
                                        ?: extractMetaContent(html, "twitter:image")
                                        ?: extractLinkHref(html, "image_src")
                                    htmlImage = rawImg?.let { resolveUrl(url, decodeHtmlEntities(it).trim()) }
                                }

                                if (extractFavicon && ytVideoId == null) {
                                    val rawFav = extractLinkHref(html, "apple-touch-icon")
                                        ?: extractLinkHref(html, "shortcut icon")
                                        ?: extractLinkHref(html, "icon")
                                    htmlFavicon = rawFav?.let { resolveUrl(url, decodeHtmlEntities(it).trim()) }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Network timeout or blocked site — keep oEmbed / ytimg / fallback favicon
            }
        }

        ExtractedLinkMetadata(
            url = url,
            title = pageTitle,
            faviconUrl = if (extractFavicon) (htmlFavicon ?: fallbackFavicon) else null,
            imageUrl = if (extractImage) htmlImage else null
        )
    }

    private fun fetchYouTubeOEmbed(videoId: String): Pair<String?, String?>? {
        return runCatching {
            val canonicalVideoUrl = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            val oembedUrl = "https://www.youtube.com/oembed?url=$canonicalVideoUrl&format=json"
            val req = Request.Builder()
                .url(oembedUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val title = json.optString("title").trim().takeIf { it.isNotBlank() }
                val thumb = json.optString("thumbnail_url").trim().takeIf { it.isNotBlank() }
                title to thumb
            }
        }.getOrNull()
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            trimmed
        }
    }

    private fun extractMetaContent(html: String, key: String): String? {
        val escaped = Regex.escape(key)
        val pattern1 = Regex(
            """<meta\b[^>]*\b(?:property|name)\s*=\s*["']$escaped["'][^>]*\bcontent\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val pattern2 = Regex(
            """<meta\b[^>]*\bcontent\s*=\s*["']([^"']+)["'][^>]*\b(?:property|name)\s*=\s*["']$escaped["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return pattern1.find(html)?.groupValues?.get(1)
            ?: pattern2.find(html)?.groupValues?.get(1)
    }

    private fun extractLinkHref(html: String, relValue: String): String? {
        val escaped = Regex.escape(relValue)
        val pattern1 = Regex(
            """<link\b[^>]*\brel\s*=\s*["'][^"']*\b$escaped\b[^"']*["'][^>]*\bhref\s*=\s*["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val pattern2 = Regex(
            """<link\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*\brel\s*=\s*["'][^"']*\b$escaped\b[^"']*["']""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return pattern1.find(html)?.groupValues?.get(1)
            ?: pattern2.find(html)?.groupValues?.get(1)
    }

    private fun extractHtmlTitle(html: String): String? {
        val titleRegex = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return titleRegex.find(html)?.groupValues?.get(1)
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String? {
        val candidate = relativeOrAbsolute.trim()
        if (candidate.isEmpty() || candidate.startsWith("data:", ignoreCase = true)) return null
        return runCatching {
            val baseUri = URI(baseUrl)
            if (candidate.startsWith("//")) {
                "${baseUri.scheme}:$candidate"
            } else {
                baseUri.resolve(candidate).toString()
            }
        }.getOrNull()
    }

    private fun decodeHtmlEntities(input: String): String {
        var decoded = input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x2F;", "/")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
        decoded = Regex("""&#(\d+);""").replace(decoded) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
        decoded = Regex("""&#x([0-9a-fA-F]+);""").replace(decoded) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }
        return decoded.replace(Regex("""\s+"""), " ")
    }

    companion object {
        private val YOUTUBE_ID_REGEX = Regex(
            """(?:youtube\.com/(?:watch\?(?:[^#\s]*&)?v=|shorts/|live/|embed/)|youtu\.be/)([a-zA-Z0-9_-]{11})""",
            RegexOption.IGNORE_CASE
        )

        fun extractYouTubeVideoId(url: String): String? {
            return YOUTUBE_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
        }
    }
}
