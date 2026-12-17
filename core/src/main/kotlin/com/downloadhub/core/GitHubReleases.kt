package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL

/** A GitHub project's newest release, for watching a program's own updates. */
object GitHubReleases {
    data class Asset(val name: String, val url: String, val size: Long)
    data class Release(val repo: String, val tag: String, val assets: List<Asset>)

    private val repoPattern = Regex("""^(?:https?://github\.com/)?([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+?)(?:\.git)?(?:/.*)?$""")

    /** "owner/repo" from a repo address or the short form; null for anything else. */
    fun repoOf(text: String): String? = repoPattern.matchEntire(text.trim().trimEnd('/'))?.groupValues?.get(1)

    fun parse(repo: String, json: String): Release? = runCatching {
        val root = parseJson(json) as JsonValue.Obj
        val tag = (root.fields["tag_name"] as JsonValue.Str).value
        val assets = (root.fields["assets"] as? JsonValue.Arr)?.items.orEmpty().mapNotNull { item ->
            val o = item as? JsonValue.Obj ?: return@mapNotNull null
            val url = (o.fields["browser_download_url"] as? JsonValue.Str)?.value ?: return@mapNotNull null
            Asset((o.fields["name"] as? JsonValue.Str)?.value ?: url.substringAfterLast('/'), url, (o.fields["size"] as? JsonValue.Num)?.value?.toLong() ?: 0)
        }
        Release(repo, tag, assets)
    }.getOrNull()

    /** The assets worth taking on this kind of device: [extensions] such as "exe", "msi" or "apk". */
    fun matching(release: Release, extensions: Set<String>): List<Asset> =
        release.assets.filter { it.name.substringAfterLast('.', "").lowercase() in extensions }

    /** Of several builds for different processors, the 64-bit Intel/AMD one; one build is taken as it is. */
    fun forThisMachine(assets: List<Asset>): List<Asset> {
        if (assets.size < 2) return assets
        val intel = assets.filter { Regex("(amd64|x64|x86_64|win64)", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
        return intel.ifEmpty { assets.filter { !Regex("(arm|386|i686|x86\\b)", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }.ifEmpty { assets.take(1) } }
    }

    /** The build for a phone: a universal one, else 64-bit ARM, else the only one. */
    fun forPhone(assets: List<Asset>): List<Asset> {
        if (assets.size < 2) return assets
        return listOf(assets.firstOrNull { it.name.contains("universal", true) }
            ?: assets.firstOrNull { Regex("(arm64|aarch64)", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
            ?: assets.firstOrNull { !Regex("(x86|armeabi|arm-)", RegexOption.IGNORE_CASE).containsMatchIn(it.name) }
            ?: assets.first())
    }

    /** Blocking; null when there is no release or the API refused. */
    fun latest(repo: String): Release? = runCatching {
        val connection = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "ODM")
        try {
            if (connection.responseCode != 200) null else parse(repo, connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
