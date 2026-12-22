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
