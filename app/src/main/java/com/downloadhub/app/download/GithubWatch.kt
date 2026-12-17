package com.downloadhub.app.download

import android.content.Context
import com.downloadhub.app.AppContainer
import com.downloadhub.app.data.model.DownloadCreateRequest
import com.downloadhub.app.data.model.DownloadSource
import com.downloadhub.core.GitHubReleases
import java.io.File

/** Watches the projects named in Advanced settings and queues the APK of a release not seen before. */
object GithubWatch {
    suspend fun refresh(context: Context, container: AppContainer) {
        val repos = container.settings.currentAdvanced().githubRepos.lines().mapNotNull { GitHubReleases.repoOf(it) }
        if (repos.isEmpty()) return
        if (container.networkMonitor.holdReason(container.settings.currentDownloadSettings()) != null) return
        val file = File(context.filesDir, "github-seen.txt")
        val seen = runCatching { file.readLines() }.getOrDefault(emptyList())
            .associate { it.substringBefore('|') to it.substringAfter('|') }.toMutableMap()
        repos.forEach { repo ->
            val release = GitHubReleases.latest(repo) ?: return@forEach
            val before = seen[repo]
            seen[repo] = release.tag
            if (before == null || before == release.tag) return@forEach
            val apks = GitHubReleases.forPhone(GitHubReleases.matching(release, setOf("apk")))
            val ids = apks.mapNotNull { asset ->
                runCatching {
                    container.repository.create(DownloadCreateRequest(DownloadSource.HTTP, asset.url, asset.name, null)).id
                }.getOrNull()
            }
            if (ids.isNotEmpty()) DownloadService.start(context, ids)
            DownloadNotifications.showInfo(context, repo, "New release: $repo", "${release.tag}" + if (ids.isEmpty()) "" else " is downloading.")
        }
        runCatching { file.writeText(seen.entries.joinToString("\n") { "${it.key}|${it.value}" }) }
    }
}
