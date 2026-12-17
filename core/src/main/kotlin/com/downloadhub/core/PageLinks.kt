package com.downloadhub.core

/** A link to a file's page on GitHub or Hugging Face, turned into the link to the file itself. */
object PageLinks {
    private val github = Regex("""^/([^/]+)/([^/]+)/blob/(.+)$""")
    private val huggingFace = Regex("""^(/(?:datasets/|spaces/)?[^/]+/[^/]+)/blob/(.+)$""")

    fun direct(url: String): String {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return url
        if (uri.userInfo != null || uri.scheme?.lowercase() != "https") return url
        val path = uri.rawPath ?: return url
        return when (uri.host?.lowercase()) {
            "github.com" -> github.find(path)?.destructured
                ?.let { (owner, repo, rest) -> "https://raw.githubusercontent.com/$owner/$repo/$rest" }
            "huggingface.co" -> huggingFace.find(path)?.destructured
                ?.let { (repo, rest) -> "https://huggingface.co$repo/resolve/$rest" }
            else -> null
        } ?: url
    }
}
