package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks VirusTotal what it knows about a file from its SHA-256 alone. The file is never
 * uploaded; an unknown hash just comes back as "not seen".
 */
object VirusTotal {
    sealed interface Result {
        data class Seen(val malicious: Int, val suspicious: Int, val harmless: Int) : Result
        data object NotSeen : Result
        data class Failed(val reason: String) : Result
    }

    fun parse(json: String): Result = runCatching {
        val stats = (((parseJson(json) as JsonValue.Obj).fields["data"] as JsonValue.Obj).fields["attributes"] as JsonValue.Obj)
            .fields["last_analysis_stats"] as JsonValue.Obj
        fun n(key: String) = (stats.fields[key] as? JsonValue.Num)?.value?.toInt() ?: 0
        Result.Seen(n("malicious"), n("suspicious"), n("harmless"))
    }.getOrElse { Result.Failed("Unreadable answer") }

    fun message(name: String, result: Result): String? = when (result) {
        is Result.Seen -> if (result.malicious + result.suspicious > 0) {
            "VirusTotal: $name is flagged by ${result.malicious} engines (${result.suspicious} suspicious)."
        } else {
            null
        }
        Result.NotSeen -> null
        is Result.Failed -> null
    }

    /** Blocking. */
    fun lookup(sha256: String, key: String): Result {
        if (key.isBlank() || !sha256.matches(Regex("[0-9a-fA-F]{64}"))) return Result.Failed("No key")
        return runCatching {
            val connection = URL("https://www.virustotal.com/api/v3/files/$sha256").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("x-apikey", key.trim())
            try {
                when (val code = connection.responseCode) {
                    200 -> parse(connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
                    404 -> Result.NotSeen
                    else -> Result.Failed("HTTP $code")
                }
            } finally {
                connection.disconnect()
            }
        }.getOrElse { Result.Failed(it.message ?: "Failed") }
    }
}
