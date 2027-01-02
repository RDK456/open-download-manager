package com.downloadhub.core

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object LinkParser {
    private val linkPattern = Regex("""(?i)(?:https?://|ftp://|magnet:\?)[^\s<>"']+""")

    fun extractFirstLink(text: String): String? =
        linkPattern.find(text)?.value?.trimEnd('.', ',', ')', ']', '}')

    fun sourceFor(link: String): DownloadSource {
        val normalized = link.trim().lowercase(Locale.US)
        return when {
            normalized.startsWith("magnet:") -> DownloadSource.TORRENT
            isYouTube(normalized) -> DownloadSource.YOUTUBE
            // Signed in: the post's own file, any kind. Not signed in, yt-dlp reads public videos.
            Telegram.handles(link) -> DownloadSource.HTTP
            // Pages too: a Spotify song is fetched from YouTube, a picture page by gallery-dl.
            Spotify.isSpotify(link) || Gallery.first(link) -> DownloadSource.YOUTUBE
            // Instagram, TikTok, Reddit, X...: a page with a video, read by yt-dlp.
            VideoSites.isVideoSite(normalized) -> DownloadSource.YOUTUBE
            // A stream playlist is not a file; yt-dlp fetches and merges its segments.
            normalized.substringBefore('?').let { it.endsWith(".m3u8") || it.endsWith(".mpd") } ->
                DownloadSource.YOUTUBE
            normalized.substringBefore('?').endsWith(".torrent", ignoreCase = true) ->
                DownloadSource.TORRENT
            else -> DownloadSource.HTTP
        }
    }

    fun isYouTube(link: String): Boolean {
        val host = runCatching { URI(link.trim()).host?.lowercase(Locale.US) }.getOrNull()
            ?: return link.trim().lowercase(Locale.US).startsWith("youtu.be/")
        return matchesHost(host, "youtu.be") || matchesHost(host, "youtube.com") ||
            matchesHost(host, "youtube-nocookie.com")
    }

    /**
     * Does this host *are* that one, or a subdomain of it?
     *
     * Comparing the host exactly misses `www.`, which is how `youtube-nocookie.com` was
     * being missed and every embed URL came through as ordinary HTTP. Comparing only by
     * suffix is not enough either: `notyoutube.com` ends with the same letters but is
     * somebody else's domain.
     */
    private fun matchesHost(host: String, domain: String): Boolean =
        host == domain || host.endsWith(".$domain")

    /**
     * Can this link actually be downloaded?
     *
     * http and https, a magnet, or a `.torrent` that is on disk. Anything else - a bare
     * file name, a title, a sentence someone pasted - has nothing behind it, and queued
     * it produces a row that can only fail. Catching that at the point of adding is the
     * difference between "that is not a link" and a download that sits in the list
     * reporting `no protocol: <the text>`.
     *
     * [localFile] is supplied when the caller already has a file in hand, so a `.torrent`
     * does not have to be re-resolved from its path.
     */
    fun isFetchable(link: String, localFile: File? = null): Boolean {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("magnet:", ignoreCase = true)) return true
        if (trimmed.startsWith("http://", ignoreCase = true)) return true
        if (trimmed.startsWith("https://", ignoreCase = true)) return true
        if (trimmed.startsWith("ftp://", ignoreCase = true)) return true
        // A file the caller already has in hand counts whatever the link text says, so a
        // `.torrent` handed over by a drop or a picker does not have to round-trip
        // through its own path.
        if (localFile?.isFile == true) return true
        if (sourceFor(trimmed) == DownloadSource.TORRENT) {
            return runCatching { File(trimmed).isFile }.getOrDefault(false)
        }
        return false
    }

    /**
     * The `dn` parameter of a magnet, which is the torrent's own name.
     *
     * Present on almost every real magnet and the only name a magnet carries, so without
     * it the list shows the raw link. A magnet has no path, so [fileNameFrom] cannot see
     * it and falls back to "download" - which is what the pre-download dialog's title and
     * the list would then say.
     */
    fun magnetDisplayName(magnet: String): String? =
        magnet.split('&')
            .firstOrNull { it.startsWith("dn=", ignoreCase = true) }
            ?.substring(3)
            ?.let { runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull() }
            ?.replace('+', ' ')
            ?.takeIf { it.isNotBlank() }

    /**
     * Is this link a video, or a site that serves video?
     *
     * This is what decides whether the quality and audio choices mean anything. They are
     * read by yt-dlp, so they were being offered for every link - a zip, a torrent, a
     * plain file - where selecting "1080p" does nothing at all and only makes the dialog
     * look like it is offering a choice it cannot honour.
     */
    fun isVideo(link: String): Boolean {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) return false
        val normalized = trimmed.lowercase(Locale.US)
        if (sourceFor(normalized) == DownloadSource.TORRENT) return false
        if (isYouTube(normalized)) return true
        val host = runCatching { URI(trimmed).host?.lowercase(Locale.US) }.getOrNull()
        if (host != null && videoHosts.any { matchesHost(host, it) }) return true
        val path = normalized.substringBefore('?').substringBefore('#')
        return videoExtensions.contains(path.substringAfterLast('.').substringAfterLast('/'))
    }

    private val videoHosts = setOf(
        "vimeo.com", "dailymotion.com", "twitch.tv", "streamable.com", "rumble.com",
        "odysee.com", "bilibili.com", "nicovideo.jp", "coub.com", "peertube.fr",
        "facebook.com", "instagram.com", "tiktok.com", "t.me", "vk.com", "rutube.ru",
        "bbc.co.uk", "bbc.com", "cnn.com", "pbs.org", "arte.tv"
    )



    /**
     * Whether a link is plainly a download: a magnet, or an http(s) link whose path ends
     * in a file extension people download, or whose query names such a file. Used to pick links up from the clipboard, where
     * an ordinary page link must be left alone.
     */
    fun looksLikeDownload(link: String): Boolean {
        val trimmed = link.trim()
        if (trimmed.startsWith("magnet:", ignoreCase = true)) return true
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) return false
        val path = runCatching { java.net.URI(trimmed).path }.getOrNull()?.lowercase(Locale.US) ?: return false
        val last = path.substringAfterLast('/')
        // A page with a type of its own (watch.php?file=film.mp4) plays the file it names.
        val name = if ('.' in last) last else queryName(trimmed)?.lowercase(Locale.US).orEmpty()
        return name.substringAfterLast('.', "") in DOWNLOAD_EXTENSIONS
    }

    private val DOWNLOAD_EXTENSIONS = setOf(
        "torrent", "zip", "rar", "7z", "tar", "gz", "xz", "bz2", "iso", "img", "dmg",
        "apk", "xapk", "exe", "msi", "deb", "rpm", "appimage",
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "flv", "wmv", "ts",
        "mp3", "m4a", "flac", "wav", "opus", "aac", "ogg",
        "pdf", "epub", "cbz", "cbr"
    )

    /**
     * File providers are inconsistent about the MIME type they report for
     * torrents, so accept either a well-known bittorrent type or a .torrent name.
     */
    fun looksLikeTorrent(name: String?, mimeType: String? = null): Boolean {
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        if (mime.contains("torrent") || mime.contains("bittorrent")) return true
        val candidate = name?.lowercase(Locale.US).orEmpty()
        return candidate.endsWith(".torrent") ||
            candidate.substringAfterLast('/', "").endsWith(".torrent")
    }

    private val programExtensions = setOf(
        "exe", "msi", "msix", "apk", "xapk", "apks", "deb", "rpm", "appimage", "pkg", "dmg",
        "jar", "war", "run", "app", "msu", "snap", "flatpak", "msc", "bat", "cmd", "sh",
        "elf", "so", "dll", "dylib", "pak", "nupkg", "crx", "xpi"
    )

    private val compressedExtensions = setOf(
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "lz", "lzma", "iso", "cab",
        "arj", "sit", "jar", "apkm", "txz", "tbz2", "z", "lha", "pak", "wim", "qcow2",
        "img", "vhd", "vhdx", "squashfs", "br"
    )

    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "odt", "ods",
        "odp", "rtf", "md", "markdown", "json", "xml", "yml", "yaml", "html", "htm", "srt", "vtt",
        "ass", "ssa", "tex", "log", "db", "sqlite", "ics", "eml", "msg"
    )

    private val audioExtensions = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "aiff", "aif", "m4b",
        "amr", "ac3", "dts", "mid", "midi", "ape", "wv", "alac", "caf", "mka"
    )

    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "flv", "wmv", "mpg", "mpeg", "ts", "3gp",
        "3g2", "mts", "m2ts", "ogv", "vob", "rm", "rmvb", "asf", "divx", "f4v", "mxf", "y4m", "m3u8",
        "dv", "mpe", "qt", "swf"
    )

    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "tiff", "tif", "svg",
        "ico", "avif", "jfif", "pjpeg", "raw", "cr2", "nef", "dng"
    )

    fun categoryFor(
        source: DownloadSource,
        fileName: String,
        mimeType: String? = null
    ): DownloadCategory {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            extension in audioExtensions || mime.startsWith("audio/") ->
                DownloadCategory.AUDIO
            extension in videoExtensions || mime.startsWith("video/") ->
                DownloadCategory.VIDEO
            extension in imageExtensions || mime.startsWith("image/") ->
                DownloadCategory.IMAGE
            extension in programExtensions || mime.contains("android.package") ||
                mime.contains("msdownload") || mime.contains("x-msdownload") ||
                mime.contains("x-executable") || mime.contains("x-msdos-program") ->
                DownloadCategory.PROGRAM
            extension in compressedExtensions || mime.contains("zip") || mime.contains("compressed") ||
                mime.contains("x-tar") || mime.contains("x-7z") || mime.contains("x-rar") ->
                DownloadCategory.COMPRESSED
            extension in documentExtensions || mime.startsWith("text/") || mime.contains("pdf") ||
                mime.contains("officedocument") || mime.contains("msword") || mime.contains("vnd.ms-") ->
                DownloadCategory.DOCUMENT
            source == DownloadSource.YOUTUBE -> DownloadCategory.VIDEO
            source == DownloadSource.TORRENT -> DownloadCategory.OTHER
            mime.contains("bittorrent") || extension == "torrent" -> DownloadCategory.FILE
            else -> DownloadCategory.FILE
        }
    }

    fun fileNameFrom(
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null
    ): String {
        dispositionName(contentDisposition)?.let { return sanitizeFileName(it) }

        // A video link's last path segment is a route, not a name: `watch?v=...`
        // gave a row the name "watch", and `/shorts/`, `/embed/` and `/live/` are
        // no better. The id is the only identifying part of the URL, so the row is
        // named after that until the extractor supplies the real title - which it
        // does the moment the download starts.
        if (isYouTube(url)) {
            val id = youTubeIdFromUrl(url)
            if (id != null) return "youtube-$id"
        }

        // Some file hosts (fuckingfast.co) put the real name in the #fragment and an opaque
        // id in the path, so a fragment that ends in a file extension wins.
        val fragment = runCatching { URI(url).fragment }.getOrNull().orEmpty()
        if (Regex(""".+\.[A-Za-z0-9]{1,5}""").matches(fragment)) return sanitizeFileName(fragment)

        val fromPath = pathName(url)
        // A signed link (`/download/<id>?name=film.mkv&sig=...`) keeps the name in its query.
        if (fromPath == null || !hasKnownType(fromPath)) queryName(url)?.let { return sanitizeFileName(it) }
        if (fromPath != null) return fromPath

        val extension = extensionForMime(mimeType)
        return if (extension.isBlank()) "download" else "download.$extension"
    }

    /** The last part of the address's path, or null when it has none. */
    fun pathName(url: String): String? {
        // The raw path: decoding it here, once, keeps a "+" a "+" and "%25" a "%".
        val raw = runCatching { URI(url).rawPath }.getOrNull().orEmpty().substringAfterLast('/')
        if (raw.isBlank()) return null
        return sanitizeFileName(
            runCatching { URLDecoder.decode(raw.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
        )
    }

    /** Whether the name ends in an extension this app knows, so ".php" or an id is not one. */
    fun hasKnownType(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.US).let { it == "torrent" || knownExtensions.any { known -> it in known } }

    private val knownExtensions = listOf(
        programExtensions, compressedExtensions, documentExtensions, audioExtensions, videoExtensions, imageExtensions
    )

    private val nameKeys = setOf("name", "filename", "file_name", "file", "fn")
    private val dispositionKeys = setOf("response-content-disposition", "content-disposition", "rscd")

    /** A file name given in the address's query, if one of the usual keys holds one. */
    private fun queryName(url: String): String? = url.substringBefore('#').substringAfter('?', "").split('&').firstNotNullOfOrNull { pair ->
        val key = pair.substringBefore('=').lowercase(Locale.US)
        if (key !in nameKeys && key !in dispositionKeys) return@firstNotNullOfOrNull null
        val value = runCatching { URLDecoder.decode(pair.substringAfter('=', ""), StandardCharsets.UTF_8.name()) }.getOrDefault("")
        val name = if (key in dispositionKeys) dispositionName(value) else value.substringBefore('?').substringAfterLast('/')
        name?.takeIf { hasKnownType(it) }
    }

    /**
     * The name a Content-Disposition header asks for (RFC 6266).
     *
     * `filename*` beats `filename` wherever it sits, a quoted value may hold `;` and `\"`,
     * a plain value may be percent-encoded, and a header the platform decoded as Latin-1
     * is put back to the UTF-8 the server sent.
     */
    fun dispositionName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        var plain: String? = null
        var extended: String? = null
        for (param in splitParams(header).drop(1)) {
            val eq = param.indexOf('=')
            if (eq < 0) continue
            val key = param.substring(0, eq).trim().lowercase(Locale.US)
            var value = param.substring(eq + 1).trim()
            if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
                value = value.substring(1, value.length - 1).replace(Regex("""\\(.)"""), "$1")
            }
            when (key) {
                "filename*" -> extended = decodeExtended(value) ?: extended
                "filename" -> plain = decodePlain(value) ?: plain
            }
        }
        return (extended ?: plain)?.takeIf { it.isNotBlank() }
    }

    private fun splitParams(header: String): List<String> {
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var quoted = false
        var escaped = false
        for (c in header) {
            when {
                escaped -> { current.append(c); escaped = false }
                quoted && c == '\\' -> { current.append(c); escaped = true }
                c == '"' -> { current.append(c); quoted = !quoted }
                c == ';' && !quoted -> { parts += current.toString(); current.setLength(0) }
                else -> current.append(c)
            }
        }
        parts += current.toString()
        return parts
    }

    private fun decodeExtended(value: String): String? {
        val first = value.indexOf('\'')
        val second = if (first >= 0) value.indexOf('\'', first + 1) else -1
        if (second < 0) return decodePlain(value)
        val charset = runCatching { java.nio.charset.Charset.forName(value.substring(0, first).ifBlank { "UTF-8" }) }
            .getOrDefault(StandardCharsets.UTF_8)
        return runCatching { URLDecoder.decode(value.substring(second + 1).replace("+", "%2B"), charset.name()) }.getOrNull()
    }

    private fun decodePlain(value: String): String? {
        var text = value
        if ('%' in text) {
            runCatching { URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8.name()) }
                .getOrNull()?.let { text = it }
        }
        if (text.any { it.code in 0x80..0xFF } && text.all { it.code <= 0xFF }) {
            val bytes = text.toByteArray(StandardCharsets.ISO_8859_1)
            val decoder = StandardCharsets.UTF_8.newDecoder()
            runCatching { decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString() }.getOrNull()?.let { text = it }
        }
        return text.ifBlank { null }
    }

    /** The URL's own name once redirects are followed, else [fallback]; adds an extension the type implies. */
    fun resolveDownloadName(finalUrl: String, disposition: String?, mimeType: String?, fallback: String): String {
        val name = fileNameFrom(finalUrl, disposition, mimeType)
        val fromHeaders = dispositionName(disposition) != null
        val base = if (fromHeaders || name != "download") name else fallback
        if ('.' in base.trim('.')) return base
        val extension = extensionForMime(mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US))
        return if (extension.isBlank()) base else "$base.$extension"
    }

    fun sanitizeFileName(value: String, fallback: String = "download"): String {
        val cleaned = value
            .replace(Regex("[\\x00-\\x1F\\x7F]"), "")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        if (cleaned.isBlank()) return fallback
        // Cut the stem, never the type. Linux and Android count bytes, not letters.
        val dot = cleaned.lastIndexOf('.')
        val type = if (dot > 0 && cleaned.length - dot <= 16) cleaned.substring(dot) else ""
        var stem = cleaned.dropLast(type.length).take(180 - type.length)
        while ((stem + type).toByteArray(Charsets.UTF_8).size > 200) stem = stem.dropLast(1)
        if (stem.lastOrNull()?.isHighSurrogate() == true) stem = stem.dropLast(1)
        val name = stem.trimEnd(' ', '.') + type
        return if (name.substringBefore('.').uppercase(Locale.US) in RESERVED_NAMES) "_$name" else name
    }

    /** Device names Windows will not let a file have, whatever its extension. */
    private val RESERVED_NAMES = setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }

    private fun extensionForMime(mimeType: String?): String = when {
        mimeType == null -> ""
        mimeType.contains("zip") -> "zip"
        mimeType.contains("torrent") || mimeType.contains("bittorrent") -> "torrent"
        mimeType.contains("matroska") -> "mkv"
        mimeType.contains("quicktime") -> "mov"
        mimeType.contains("x-matroska") -> "mkv"
        mimeType.contains("pdf") -> "pdf"
        mimeType.contains("json") -> "json"
        mimeType.contains("image") -> "jpg"
        mimeType.contains("audio") -> "m4a"
        mimeType.contains("video") -> "mp4"
        else -> ""
    }
}
