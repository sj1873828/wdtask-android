package com.example.data.remote

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory

data class WebDavResource(
    val name: String,
    val href: String,
    val isDirectory: Boolean,
    val contentLength: Long = 0L
)

object WebDavXmlParser {

    /**
     * Parses the PROPFIND XML response and extracts file names.
     */
    fun parseFileList(xmlContent: String): List<String> {
        val files = mutableListOf<String>()
        try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = true
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xmlContent))

            var eventType = parser.eventType
            var insideHref = false

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name.equals("href", ignoreCase = true)) {
                            insideHref = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideHref) {
                            val rawText = parser.text?.trim()
                            if (!rawText.isNullOrEmpty()) {
                                val cleanHref = URLDecoder.decode(rawText, "UTF-8")
                                val filename = cleanHref.trimEnd('/').substringAfterLast('/')
                                if (filename.isNotEmpty() && !files.contains(filename)) {
                                    files.add(filename)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("href", ignoreCase = true)) {
                            insideHref = false
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return files
    }

    /**
     * Parses PROPFIND XML into structured [WebDavResource] entries, excluding the root directory itself.
     */
    fun parseResources(xmlContent: String, requestUrl: String): List<WebDavResource> {
        val resources = mutableListOf<WebDavResource>()
        val trimmedXml = xmlContent.trim()
        if (trimmedXml.isEmpty()) return emptyList()

        val requestPath = runCatching {
            val raw = URI(WebDavClient.normalizeUrl(requestUrl)).path.orEmpty()
            URLDecoder.decode(raw, "UTF-8").trimEnd('/')
        }.getOrDefault("").trimEnd('/')

        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val builder = factory.newDocumentBuilder()
            val document = builder.parse(InputSource(StringReader(trimmedXml)))

            val responseElements = collectElementsByLocalName(document.documentElement, "response")
            for (respEl in responseElements) {
                val rawHref = findFirstChildTextByLocalName(respEl, "href")?.trim().orEmpty()
                if (rawHref.isEmpty()) continue

                val displayName = findFirstChildTextByLocalName(respEl, "displayname")?.trim().orEmpty()
                val contentLength = findFirstChildTextByLocalName(respEl, "getcontentlength")
                    ?.trim()
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
                val resourceTypeEl = collectElementsByLocalName(respEl, "resourcetype").firstOrNull()
                val isCollection = resourceTypeEl != null &&
                    collectElementsByLocalName(resourceTypeEl, "collection").isNotEmpty()

                val decodedHrefPath = runCatching {
                    val pathOnly = if (rawHref.startsWith("http", ignoreCase = true)) {
                        URI(rawHref).path.orEmpty()
                    } else {
                        rawHref
                    }
                    URLDecoder.decode(pathOnly, "UTF-8")
                }.getOrElse {
                    runCatching { URLDecoder.decode(rawHref, "UTF-8") }.getOrDefault(rawHref)
                }

                val normalizedHrefPath = decodedHrefPath.trimEnd('/')
                val isRootSelf = normalizedHrefPath.equals(requestPath, ignoreCase = true)
                if (!isRootSelf && normalizedHrefPath.isNotEmpty()) {
                    val isDir = isCollection || decodedHrefPath.endsWith("/")
                    val resolvedName = displayName.takeIf { it.isNotEmpty() }
                        ?: normalizedHrefPath.substringAfterLast('/')
                    if (resolvedName.isNotEmpty() && !resolvedName.startsWith(".")) {
                        resources.add(
                            WebDavResource(
                                name = resolvedName,
                                href = rawHref,
                                isDirectory = isDir,
                                contentLength = contentLength
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return resources.distinctBy { "${it.name}:${it.isDirectory}" }
    }

    private fun elementLocalName(node: Node): String {
        val local = node.localName
        if (!local.isNullOrBlank()) return local.lowercase()
        val raw = node.nodeName.orEmpty()
        return raw.substringAfter(':').lowercase()
    }

    private fun collectElementsByLocalName(root: Element?, targetLocalName: String): List<Element> {
        if (root == null) return emptyList()
        val result = mutableListOf<Element>()
        val target = targetLocalName.lowercase()
        fun walk(el: Element) {
            if (elementLocalName(el) == target) {
                result.add(el)
            }
            val children = el.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child is Element) {
                    walk(child)
                }
            }
        }
        walk(root)
        return result
    }

    private fun findFirstChildTextByLocalName(root: Element, targetLocalName: String): String? {
        val matches = collectElementsByLocalName(root, targetLocalName)
        return matches.firstOrNull()?.textContent
    }
}
