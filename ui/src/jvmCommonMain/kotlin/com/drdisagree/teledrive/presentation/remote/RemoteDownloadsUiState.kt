package com.drdisagree.teledrive.presentation.remote

import com.drdisagree.teledrive.domain.model.GitHubSecretInfo
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.model.RemoteLinkKind
import com.drdisagree.teledrive.domain.model.TeleDriveTelegramDefaults

data class RemoteDownloadsUiState(
    val config: RemoteDownloadConfig = RemoteDownloadConfig(),
    val configLoaded: Boolean = false,
    val url: String = "",
    val detectedKind: RemoteLinkKind = RemoteLinkKind.INVALID,
    val suggestedDownloader: RemoteDownloader = RemoteDownloader.AUTO,
    val destination: RemoteDestination = RemoteDestination.TELEGRAM,
    val downloader: RemoteDownloader = RemoteDownloader.AUTO,
    val customFilename: String = "",
    val encryptGdrive: Boolean = true,
    val ytDlpFormat: String = RemoteDownloadRequest.DEFAULT_YT_DLP_FORMAT,
    val dispatching: Boolean = false,
    val runs: List<RemoteDownloadRun> = emptyList(),
    val loadingRuns: Boolean = false,
    val runsError: String? = null,
    val cancellingRunId: Long? = null,
    val testingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestState? = null,
    val secrets: Map<String, GitHubSecretInfo> = emptyMap(),
    val loadingSecrets: Boolean = false,
    val secretsError: String? = null,
    val busySecretName: String? = null,
    val syncingTelegramDefaults: Boolean = false,
    val teleDriveDefaults: TeleDriveTelegramDefaults = TeleDriveTelegramDefaults()
) {
    val activeRunCount: Int
        get() = runs.count { it.isActive }

    val canDispatch: Boolean
        get() = config.isConfigured && detectedKind != RemoteLinkKind.INVALID && !dispatching
}

sealed interface ConnectionTestState {
    data class Success(val workflowName: String) : ConnectionTestState
    data class Failure(val message: String) : ConnectionTestState
}
