package com.drdisagree.teledrive.core.remote

import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.model.RemoteLinkKind

/**
 * Classifies user-supplied links locally so the UI can show what engine will handle them before
 * dispatching the workflow.
 */
object RemoteDownloadLinkClassifier {

    private val mediaHosts = setOf(
        "youtube.com",
        "youtu.be",
        "music.youtube.com",
        "twitch.tv",
        "vimeo.com",
        "x.com",
        "twitter.com",
        "instagram.com",
        "tiktok.com",
        "reddit.com",
        "v.redd.it",
        "soundcloud.com",
        "bilibili.com",
        "dailymotion.com",
        "facebook.com",
        "fb.watch",
        "nicovideo.jp",
        "bandcamp.com",
        "streamable.com",
        "odysee.com",
        "rumble.com",
        "kick.com",
        "loom.com",
        "ted.com",
        "mixcloud.com"
    )

    fun classify(rawUrl: String): RemoteLinkKind {
        val url = rawUrl.trim()
        if (url.isEmpty()) return RemoteLinkKind.INVALID
        val lower = url.lowercase()

        if (lower.startsWith("magnet:?")) return RemoteLinkKind.MAGNET
        if (!lower.startsWith("http://") &&
            !lower.startsWith("https://") &&
            !lower.startsWith("ftp://")
        ) {
            return RemoteLinkKind.INVALID
        }

        val afterScheme = lower.substringAfter("://")
        val hostAndPort = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = hostAndPort.substringAfterLast('@').substringBefore(':')
        if (host.isBlank()) return RemoteLinkKind.INVALID

        val pathPart = afterScheme
            .substringAfter('/', missingDelimiterValue = "")
            .substringBefore('?')
            .substringBefore('#')

        return when {
            pathPart.endsWith(".torrent") -> RemoteLinkKind.TORRENT
            isMediaHost(host) -> RemoteLinkKind.MEDIA
            else -> RemoteLinkKind.DIRECT
        }
    }

    fun isValid(rawUrl: String): Boolean = classify(rawUrl) != RemoteLinkKind.INVALID

    fun suggestedDownloader(rawUrl: String): RemoteDownloader = when (classify(rawUrl)) {
        RemoteLinkKind.MEDIA -> RemoteDownloader.YT_DLP
        RemoteLinkKind.MAGNET, RemoteLinkKind.TORRENT, RemoteLinkKind.DIRECT -> RemoteDownloader.ARIA2
        RemoteLinkKind.INVALID -> RemoteDownloader.AUTO
    }

    private fun isMediaHost(host: String): Boolean =
        mediaHosts.any { domain -> host == domain || host.endsWith(".$domain") }
}
