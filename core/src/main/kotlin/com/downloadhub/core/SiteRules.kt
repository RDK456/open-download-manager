package com.downloadhub.core

import java.net.URI

/** Per-site settings, one `host=connections` per line; a rule covers the site's subdomains. */
object SiteRules {
    fun connectionsFor(url: String, rules: List<String>): Int? {
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.lowercase() ?: return null
        return rules.firstNotNullOfOrNull { rule ->
            val name = rule.substringBefore('=').trim().lowercase()
            rule.substringAfter('=', "").trim().toIntOrNull()
                ?.takeIf { name.isNotEmpty() && (host == name || host.endsWith(".$name")) }
                ?.coerceIn(1, 16)
        }
    }
}
