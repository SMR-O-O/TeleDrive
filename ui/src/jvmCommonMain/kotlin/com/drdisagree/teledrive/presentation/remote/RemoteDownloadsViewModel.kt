package com.drdisagree.teledrive.presentation.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.remote.RemoteDownloadLinkClassifier
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.repository.RemoteDownloadRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.remote_config_saved
import com.drdisagree.teledrive.resources.remote_dispatch_success
import com.drdisagree.teledrive.resources.remote_run_cancel_requested
import com.drdisagree.teledrive.resources.remote_token_cleared
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RemoteDownloadsViewModel(
    private val repository: RemoteDownloadRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RemoteDownloadsUiState())
    val uiState: StateFlow<RemoteDownloadsUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var defaultsInitialized = false

    init {
        viewModelScope.launch {
            val defaults = repository.getTeleDriveTelegramDefaults()
            _uiState.update { it.copy(teleDriveDefaults = defaults) }
        }
        viewModelScope.launch {
            repository.observeConfig().collect { config ->
                val wasConfigured = _uiState.value.config.isConfigured
                _uiState.update { state ->
                    state.copy(
                        config = config,
                        configLoaded = true,
                        destination = if (!defaultsInitialized) config.defaultDestination else state.destination,
                        encryptGdrive = if (!defaultsInitialized) config.encryptGdrive else state.encryptGdrive
                    )
                }
                defaultsInitialized = true
                if (config.isConfigured && !wasConfigured) {
                    refreshRuns()
                    refreshSecrets()
                } else if (!config.isConfigured) {
                    _uiState.update {
                        it.copy(
                            runs = emptyList(),
                            runsError = null,
                            secrets = emptyMap(),
                            secretsError = null
                        )
                    }
                }
            }
        }
    }

    fun onUrlChange(value: String) {
        _uiState.update {
            it.copy(
                url = value,
                detectedKind = RemoteDownloadLinkClassifier.classify(value),
                suggestedDownloader = RemoteDownloadLinkClassifier.suggestedDownloader(value)
            )
        }
    }

    fun onDestinationChange(destination: RemoteDestination) {
        _uiState.update { it.copy(destination = destination) }
        viewModelScope.launch {
            repository.updateDefaults(destination, _uiState.value.encryptGdrive)
        }
    }

    fun onDownloaderChange(downloader: RemoteDownloader) {
        _uiState.update { it.copy(downloader = downloader) }
    }

    fun onCustomFilenameChange(filename: String) {
        _uiState.update { it.copy(customFilename = filename) }
    }

    fun onEncryptGdriveChange(encrypt: Boolean) {
        _uiState.update { it.copy(encryptGdrive = encrypt) }
        viewModelScope.launch {
            repository.updateDefaults(_uiState.value.destination, encrypt)
        }
    }

    fun onYtDlpFormatChange(format: String) {
        _uiState.update { it.copy(ytDlpFormat = format) }
    }

    fun dispatch() {
        val state = _uiState.value
        if (!state.canDispatch) return
        val request = RemoteDownloadRequest(
            url = state.url.trim(),
            destination = state.destination,
            downloader = state.downloader,
            customFilename = state.customFilename.trim(),
            encryptGdrive = state.encryptGdrive,
            ytDlpFormat = state.ytDlpFormat.trim().ifEmpty {
                RemoteDownloadRequest.DEFAULT_YT_DLP_FORMAT
            }
        )
        _uiState.update { it.copy(dispatching = true) }
        viewModelScope.launch {
            when (val result = repository.dispatch(request)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            dispatching = false,
                            url = "",
                            customFilename = "",
                            detectedKind = RemoteDownloadLinkClassifier.classify(""),
                            suggestedDownloader = RemoteDownloader.AUTO
                        )
                    }
                    _messages.tryEmit(UiText.Resource(Res.string.remote_dispatch_success))
                    delay(DISPATCH_REFRESH_DELAY_MS)
                    refreshRuns()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(dispatching = false) }
                    _messages.tryEmit(result.error.toReadableUiText())
                }
            }
        }
    }

    fun refreshRuns(silent: Boolean = false) {
        if (!_uiState.value.config.isConfigured) return
        if (_uiState.value.loadingRuns) return
        if (!silent) {
            _uiState.update { it.copy(loadingRuns = true, runsError = null) }
        }
        viewModelScope.launch {
            when (val result = repository.fetchRuns(limit = 20)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        runs = result.value,
                        loadingRuns = false,
                        runsError = null
                    )
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        loadingRuns = false,
                        runsError = result.error.describe()
                    )
                }
            }
        }
    }

    fun cancelRun(runId: Long) {
        _uiState.update { it.copy(cancellingRunId = runId) }
        viewModelScope.launch {
            when (val result = repository.cancelRun(runId)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(cancellingRunId = null) }
                    _messages.tryEmit(UiText.Resource(Res.string.remote_run_cancel_requested))
                    delay(1_500L)
                    refreshRuns(silent = true)
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(cancellingRunId = null) }
                    _messages.tryEmit(result.error.toReadableUiText())
                }
            }
        }
    }

    fun refreshSecrets() {
        if (!_uiState.value.config.isConfigured) return
        if (_uiState.value.loadingSecrets) return
        _uiState.update { it.copy(loadingSecrets = true, secretsError = null) }
        viewModelScope.launch {
            val defaults = repository.getTeleDriveTelegramDefaults()
            when (val result = repository.listSecrets()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        secrets = result.value.associateBy { info -> info.name },
                        loadingSecrets = false,
                        secretsError = null,
                        teleDriveDefaults = defaults
                    )
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        loadingSecrets = false,
                        secretsError = result.error.describeSecrets(),
                        teleDriveDefaults = defaults
                    )
                }
            }
        }
    }

    fun saveSecret(name: String, plaintextValue: String, onSaved: () -> Unit = {}) {
        _uiState.update { it.copy(busySecretName = name) }
        viewModelScope.launch {
            when (val result = repository.putSecret(name, plaintextValue)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(busySecretName = null) }
                    _messages.tryEmit(UiText.Plain("$name saved to GitHub Actions"))
                    onSaved()
                    refreshSecrets()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(busySecretName = null) }
                    _messages.tryEmit(UiText.Plain(result.error.describeSecrets()))
                }
            }
        }
    }

    fun deleteSecret(name: String) {
        _uiState.update { it.copy(busySecretName = name) }
        viewModelScope.launch {
            when (val result = repository.deleteSecret(name)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            busySecretName = null,
                            secrets = it.secrets - name
                        )
                    }
                    _messages.tryEmit(UiText.Plain("$name removed from GitHub Actions"))
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(busySecretName = null) }
                    _messages.tryEmit(UiText.Plain(result.error.describeSecrets()))
                }
            }
        }
    }

    fun syncTelegramDefaults() {
        _uiState.update { it.copy(syncingTelegramDefaults = true) }
        viewModelScope.launch {
            when (val result = repository.syncTelegramDefaultsToGitHub()) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(syncingTelegramDefaults = false) }
                    _messages.tryEmit(
                        UiText.Plain("Synced ${result.value} Telegram setting(s) to GitHub Secrets")
                    )
                    refreshSecrets()
                }

                is AppResult.Failure -> {
                    _uiState.update { it.copy(syncingTelegramDefaults = false) }
                    _messages.tryEmit(UiText.Plain(result.error.describeSecrets()))
                }
            }
        }
    }

    fun saveConfig(
        owner: String,
        repo: String,
        branch: String,
        workflowFile: String,
        newToken: String?,
        defaultDestination: RemoteDestination,
        encryptGdrive: Boolean,
        testAfterSave: Boolean = false
    ) {
        viewModelScope.launch {
            repository.saveConfig(
                owner = owner,
                repo = repo,
                branch = branch,
                workflowFile = workflowFile,
                token = newToken,
                defaultDestination = defaultDestination,
                encryptGdrive = encryptGdrive
            )
            _uiState.update {
                it.copy(
                    destination = defaultDestination,
                    encryptGdrive = encryptGdrive,
                    connectionTestResult = null
                )
            }
            _messages.tryEmit(UiText.Resource(Res.string.remote_config_saved))
            if (testAfterSave) {
                testConnection()
            } else {
                refreshRuns()
                refreshSecrets()
            }
        }
    }

    fun clearToken() {
        viewModelScope.launch {
            repository.clearToken()
            _uiState.update {
                it.copy(
                    connectionTestResult = null,
                    runs = emptyList(),
                    secrets = emptyMap(),
                    secretsError = null
                )
            }
            _messages.tryEmit(UiText.Resource(Res.string.remote_token_cleared))
        }
    }

    fun testConnection() {
        _uiState.update { it.copy(testingConnection = true, connectionTestResult = null) }
        viewModelScope.launch {
            when (val result = repository.testConnection()) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            testingConnection = false,
                            connectionTestResult = ConnectionTestState.Success(result.value)
                        )
                    }
                    refreshRuns()
                    refreshSecrets()
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        testingConnection = false,
                        connectionTestResult = ConnectionTestState.Failure(result.error.describe())
                    )
                }
            }
        }
    }

    fun clearConnectionTestResult() {
        _uiState.update { it.copy(connectionTestResult = null) }
    }

    private fun AppError.toReadableUiText(): UiText = when (this) {
        is AppError.AuthenticationFailed -> UiText.Plain(reason ?: "GitHub authentication failed")
        is AppError.UnsupportedOperation -> UiText.Plain(reason ?: "Unsupported link")
        is AppError.Unknown -> UiText.Plain(message ?: "Request failed")
        else -> toUiText()
    }

    private fun AppError.describe(): String = when (this) {
        is AppError.AuthenticationFailed -> reason ?: "GitHub authentication failed (check token scopes)"
        is AppError.NotFound -> "Repository or workflow file not found"
        is AppError.RateLimited -> "GitHub API rate limit reached"
        is AppError.NetworkUnavailable -> "Could not reach GitHub"
        is AppError.AuthenticationRequired -> "Configure GitHub repo and token first"
        is AppError.UnsupportedOperation -> reason ?: "Unsupported link"
        is AppError.Unknown -> message ?: "GitHub request failed"
        else -> toString()
    }

    private fun AppError.describeSecrets(): String = when (this) {
        is AppError.AuthenticationFailed ->
            "Token needs Secrets: Read and write permission (${reason ?: "403/401"})"
        is AppError.NotFound -> "No Telegram credentials or storage channel found in TeleDrive yet"
        is AppError.EncryptionFailure -> "Could not encrypt secret for GitHub Actions"
        else -> describe()
    }

    companion object {
        const val ACTIVE_POLL_INTERVAL_MS = 5_000L
        const val IDLE_POLL_INTERVAL_MS = 30_000L
        private const val DISPATCH_REFRESH_DELAY_MS = 2_000L
    }
}
