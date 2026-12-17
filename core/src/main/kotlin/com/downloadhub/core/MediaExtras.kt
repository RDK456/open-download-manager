package com.downloadhub.core

/** The yt-dlp options that come from the media settings and from a `#t=start,end` on the link. */
object MediaExtras {
    private val time = """(?:\d+:)?(?:\d+:)?\d+(?:\.\d+)?"""
    private val cut = Regex("""#t=($time),($time)$""")

    /** Options that would run a program or write outside the download, so they are never passed on. */
    private val refused = setOf(
        "--exec", "--exec-before-download", "--netrc-cmd", "--config-location", "--config-locations",
        "--plugin-dirs", "--downloader", "--external-downloader", "--print-to-file", "--ffmpeg-location", "--alias"
    )

    /** [dir] is where the chapter files go: yt-dlp otherwise writes them to the working folder. */
    fun args(url: String, splitChapters: Boolean, asMp4: Boolean, extra: String, dir: String? = null): List<String> = buildList {
        cut.find(url)?.let {
            add("--download-sections"); add("*${it.groupValues[1]}-${it.groupValues[2]}"); add("--force-keyframes-at-cuts")
        }
        if (splitChapters) {
            add("--split-chapters")
            if (dir != null) { add("-o"); add("chapter:" + dir.trimEnd('/', '\\') + "/%(title)s - %(section_number)03d %(section_title)s.%(ext)s") }
        }
        if (asMp4) { add("--remux-video"); add("mp4") }
        addAll(split(extra))
    }

    /** Splits like a command line, honouring double quotes. Empty if anything in it is refused. */
    fun split(text: String): List<String> {
        val words = Regex(""""([^"]*)"|(\S+)""").findAll(text).map { it.groups[1]?.value ?: it.value }.toList()
        val bad = words.any { word ->
            val name = word.substringBefore('=').lowercase()
            // yt-dlp accepts any unambiguous start of a long option.
            name.startsWith("--") && name.length > 3 && refused.any { it.startsWith(name) }
        }
        return if (bad) emptyList() else words
    }
}
