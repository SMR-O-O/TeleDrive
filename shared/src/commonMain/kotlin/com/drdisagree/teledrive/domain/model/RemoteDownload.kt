package com.drdisagree.teledrive.domain.model

enum class RemoteDestination(val wireValue: String) {
    TELEGRAM("telegram"),
    GDRIVE("gdrive");

    companion object {
        fun fromWire(value: String?): RemoteDestination =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: TELEGRAM
    }
}

enum class RemoteDownloader(val wireValue: String) {
    AUTO("auto"),
    ARIA2("aria2"),
    YT_DLP("yt-dlp");

    companion object {
        fun fromWire(value: String?): RemoteDownloader =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class RemoteLinkKind {
    MAGNET,
    TORRENT,
    MEDIA,
    DIRECT,
    INVALID
}

enum class RemoteRunStatus {
    QUEUED,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED,
    UNKNOWN
}

data class RemoteDownloadConfig(
    val githubOwner: String = "",
    val githubRepo: String = "",
    val githubBranch: String = DEFAULT_BRANCH,
    val workflowFile: String = DEFAULT_WORKFLOW,
    val hasToken: Boolean = false,
    val defaultDestination: RemoteDestination = RemoteDestination.TELEGRAM,
    val encryptGdrive: Boolean = true
) {
    val isConfigured: Boolean
        get() = githubOwner.isNotBlank() &&
            githubRepo.isNotBlank() &&
            githubBranch.isNotBlank() &&
            workflowFile.isNotBlank() &&
            hasToken

    companion object {
        const val DEFAULT_BRANCH = "master"
        const val DEFAULT_WORKFLOW = "remote_download.yml"
    }
}

data class RemoteDownloadRequest(
    val url: String,
    val destination: RemoteDestination,
    val downloader: RemoteDownloader = RemoteDownloader.AUTO,
    val customFilename: String = "",
    val encryptGdrive: Boolean = true,
    val ytDlpFormat: String = DEFAULT_YT_DLP_FORMAT
) {
    companion object {
        const val DEFAULT_YT_DLP_FORMAT = "bestvideo+bestaudio/best"
    }
}

data class RemoteDownloadRun(
    val id: Long,
    val runNumber: Int,
    val title: String,
    val status: RemoteRunStatus,
    val conclusion: String?,
    val currentStep: String?,
    val completedSteps: Int,
    val totalSteps: Int,
    val htmlUrl: String,
    val createdAt: String,
    val updatedAt: String
) {
    val isActive: Boolean
        get() = status == RemoteRunStatus.QUEUED || status == RemoteRunStatus.IN_PROGRESS

    val progressFraction: Float?
        get() = if (totalSteps > 0 && isActive) {
            (completedSteps.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

data class GitHubSecretInfo(
    val name: String,
    val updatedAt: String
)

enum class RemoteSecretGroup {
    TELEGRAM,
    GDRIVE
}

data class RemoteSecretSpec(
    val name: String,
    val label: String,
    val helper: String,
    val group: RemoteSecretGroup,
    val required: Boolean = false,
    val multiline: Boolean = false
)

object RemoteSecretsCatalog {
    const val TELEGRAM_CHANNEL_ID = "TELEGRAM_CHANNEL_ID"
    const val TELEGRAM_API_ID = "TELEGRAM_API_ID"
    const val TELEGRAM_API_HASH = "TELEGRAM_API_HASH"
    const val TELEGRAM_BOT_TOKEN = "TELEGRAM_BOT_TOKEN"
    const val TELEGRAM_SESSION = "TELEGRAM_SESSION"
    const val RCLONE_CONFIG_BASE64 = "RCLONE_CONFIG_BASE64"
    const val RCLONE_GDRIVE_REMOTE = "RCLONE_GDRIVE_REMOTE"

    val telegram: List<RemoteSecretSpec> = listOf(
        RemoteSecretSpec(
            name = TELEGRAM_CHANNEL_ID,
            label = "Channel ID",
            helper = "Private channel ID (e.g. -1001234567890) or @username.",
            group = RemoteSecretGroup.TELEGRAM,
            required = true
        ),
        RemoteSecretSpec(
            name = TELEGRAM_API_ID,
            label = "Telegram API ID",
            helper = "Enables MTProto uploads up to 2 GB (auto-split above 1.9 GB).",
            group = RemoteSecretGroup.TELEGRAM
        ),
        RemoteSecretSpec(
            name = TELEGRAM_API_HASH,
            label = "Telegram API Hash",
            helper = "Matching API hash from my.telegram.org.",
            group = RemoteSecretGroup.TELEGRAM
        ),
        RemoteSecretSpec(
            name = TELEGRAM_BOT_TOKEN,
            label = "Bot Token",
            helper = "Add bot as channel admin. Up to 2 GB with API ID/Hash, or 50 MB without.",
            group = RemoteSecretGroup.TELEGRAM
        ),
        RemoteSecretSpec(
            name = TELEGRAM_SESSION,
            label = "Telethon StringSession (optional)",
            helper = "Not needed when using a Bot Token with API ID/Hash.",
            group = RemoteSecretGroup.TELEGRAM
        )
    )

    val gdrive: List<RemoteSecretSpec> = listOf(
        RemoteSecretSpec(
            name = RCLONE_CONFIG_BASE64,
            label = "rclone.conf (raw or Base64)",
            helper = "Paste raw rclone.conf text (auto-encoded to Base64) or an existing Base64 string.",
            group = RemoteSecretGroup.GDRIVE,
            required = true,
            multiline = true
        ),
        RemoteSecretSpec(
            name = RCLONE_GDRIVE_REMOTE,
            label = "Custom remote name (optional)",
            helper = "Overrides default gdrive-crypt: / gdrive: remote (e.g. mycrypt:).",
            group = RemoteSecretGroup.GDRIVE
        )
    )
}

data class TeleDriveTelegramDefaults(
    val apiId: String? = null,
    val apiHash: String? = null,
    val channelId: String? = null
) {
    val availableCount: Int
        get() = listOfNotNull(
            apiId?.takeIf { it.isNotBlank() },
            apiHash?.takeIf { it.isNotBlank() },
            channelId?.takeIf { it.isNotBlank() }
        ).size
}
