package com.drdisagree.teledrive.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.remote.GitHubActionsClient
import com.drdisagree.teledrive.core.remote.GitHubWorkflowTarget
import com.drdisagree.teledrive.core.remote.RemoteDownloadLinkClassifier
import com.drdisagree.teledrive.data.local.preferences.PreferenceKeys
import com.drdisagree.teledrive.domain.model.GitHubSecretInfo
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.RemoteSecretsCatalog
import com.drdisagree.teledrive.domain.model.TeleDriveTelegramDefaults
import com.drdisagree.teledrive.domain.repository.RemoteDownloadRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.io.encoding.Base64

class RemoteDownloadRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val credentialCipher: CredentialCipher,
    private val settingsRepository: SettingsRepository,
    private val client: GitHubActionsClient
) : RemoteDownloadRepository {

    override fun observeConfig(): Flow<RemoteDownloadConfig> =
        dataStore.data.map { prefs ->
            RemoteDownloadConfig(
                githubOwner = prefs[PreferenceKeys.REMOTE_GITHUB_OWNER].orEmpty(),
                githubRepo = prefs[PreferenceKeys.REMOTE_GITHUB_REPO].orEmpty(),
                githubBranch = prefs[PreferenceKeys.REMOTE_GITHUB_BRANCH]
                    ?.takeIf { it.isNotBlank() }
                    ?: RemoteDownloadConfig.DEFAULT_BRANCH,
                workflowFile = prefs[PreferenceKeys.REMOTE_GITHUB_WORKFLOW]
                    ?.takeIf { it.isNotBlank() }
                    ?: RemoteDownloadConfig.DEFAULT_WORKFLOW,
                hasToken = !prefs[PreferenceKeys.REMOTE_GITHUB_TOKEN_ENCRYPTED].isNullOrBlank(),
                defaultDestination = RemoteDestination.fromWire(
                    prefs[PreferenceKeys.REMOTE_DEFAULT_DESTINATION]
                ),
                encryptGdrive = prefs[PreferenceKeys.REMOTE_ENCRYPT_GDRIVE] ?: true
            )
        }

    override suspend fun saveConfig(
        owner: String,
        repo: String,
        branch: String,
        workflowFile: String,
        token: String?,
        defaultDestination: RemoteDestination,
        encryptGdrive: Boolean
    ) {
        val sealedToken = token?.trim()?.takeIf { it.isNotEmpty() }?.let(::seal)
        dataStore.edit { prefs ->
            prefs[PreferenceKeys.REMOTE_GITHUB_OWNER] = owner.trim()
            prefs[PreferenceKeys.REMOTE_GITHUB_REPO] = repo.trim()
            prefs[PreferenceKeys.REMOTE_GITHUB_BRANCH] = branch.trim()
                .ifEmpty { RemoteDownloadConfig.DEFAULT_BRANCH }
            prefs[PreferenceKeys.REMOTE_GITHUB_WORKFLOW] = workflowFile.trim()
                .ifEmpty { RemoteDownloadConfig.DEFAULT_WORKFLOW }
            prefs[PreferenceKeys.REMOTE_DEFAULT_DESTINATION] = defaultDestination.wireValue
            prefs[PreferenceKeys.REMOTE_ENCRYPT_GDRIVE] = encryptGdrive
            if (sealedToken != null) {
                prefs[PreferenceKeys.REMOTE_GITHUB_TOKEN_ENCRYPTED] = sealedToken
            }
        }
    }

    override suspend fun clearToken() {
        dataStore.edit { prefs ->
            prefs.remove(PreferenceKeys.REMOTE_GITHUB_TOKEN_ENCRYPTED)
        }
    }

    override suspend fun updateDefaults(destination: RemoteDestination, encryptGdrive: Boolean) {
        dataStore.edit { prefs ->
            prefs[PreferenceKeys.REMOTE_DEFAULT_DESTINATION] = destination.wireValue
            prefs[PreferenceKeys.REMOTE_ENCRYPT_GDRIVE] = encryptGdrive
        }
    }

    override suspend fun testConnection(): AppResult<String> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.verifyWorkflow(target)
    }

    override suspend fun dispatch(request: RemoteDownloadRequest): AppResult<Unit> {
        if (!RemoteDownloadLinkClassifier.isValid(request.url)) {
            return AppResult.Failure(
                AppError.UnsupportedOperation("URL must start with magnet:, http://, https://, or ftp://")
            )
        }
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.dispatchWorkflow(target, request)
    }

    override suspend fun fetchRuns(limit: Int): AppResult<List<RemoteDownloadRun>> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.listRuns(target, limit)
    }

    override suspend fun cancelRun(runId: Long): AppResult<Unit> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.cancelRun(target, runId)
    }

    override suspend fun listSecrets(): AppResult<List<GitHubSecretInfo>> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.listSecrets(target)
    }

    override suspend fun putSecret(name: String, plaintextValue: String): AppResult<Unit> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        val trimmed = plaintextValue.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Failure(AppError.UnsupportedOperation("Secret value cannot be empty"))
        }
        val normalized = if (name == RemoteSecretsCatalog.RCLONE_CONFIG_BASE64) {
            normalizeRcloneConfig(trimmed)
        } else {
            trimmed
        }
        return client.putSecret(target, name, normalized)
    }

    override suspend fun deleteSecret(name: String): AppResult<Unit> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        return client.deleteSecret(target, name)
    }

    override suspend fun getTeleDriveTelegramDefaults(): TeleDriveTelegramDefaults {
        val prefs = settingsRepository.preferences.first()
        val creds = runCatching { settingsRepository.getTelegramCredentials() }.getOrNull()
        return TeleDriveTelegramDefaults(
            apiId = creds?.apiId?.toString(),
            apiHash = creds?.apiHash,
            channelId = prefs.storageChatId?.toString()
        )
    }

    override suspend fun syncTelegramDefaultsToGitHub(): AppResult<Int> {
        val target = resolveTarget()
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        val defaults = getTeleDriveTelegramDefaults()
        val pairs = buildList {
            defaults.channelId?.takeIf { it.isNotBlank() }?.let {
                add(RemoteSecretsCatalog.TELEGRAM_CHANNEL_ID to it)
            }
            defaults.apiId?.takeIf { it.isNotBlank() }?.let {
                add(RemoteSecretsCatalog.TELEGRAM_API_ID to it)
            }
            defaults.apiHash?.takeIf { it.isNotBlank() }?.let {
                add(RemoteSecretsCatalog.TELEGRAM_API_HASH to it)
            }
        }
        if (pairs.isEmpty()) {
            return AppResult.Failure(
                AppError.NotFound
            )
        }
        for ((name, value) in pairs) {
            when (val res = client.putSecret(target, name, value)) {
                is AppResult.Success -> Unit
                is AppResult.Failure -> return res
            }
        }
        return AppResult.Success(pairs.size)
    }

    private suspend fun resolveTarget(): GitHubWorkflowTarget? {
        val prefs = dataStore.data.first()
        val owner = prefs[PreferenceKeys.REMOTE_GITHUB_OWNER].orEmpty().trim()
        val repo = prefs[PreferenceKeys.REMOTE_GITHUB_REPO].orEmpty().trim()
        val branch = prefs[PreferenceKeys.REMOTE_GITHUB_BRANCH]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: RemoteDownloadConfig.DEFAULT_BRANCH
        val workflow = prefs[PreferenceKeys.REMOTE_GITHUB_WORKFLOW]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: RemoteDownloadConfig.DEFAULT_WORKFLOW
        val sealedToken = prefs[PreferenceKeys.REMOTE_GITHUB_TOKEN_ENCRYPTED] ?: return null
        val token = unseal(sealedToken)?.takeIf { it.isNotBlank() } ?: return null
        if (owner.isEmpty() || repo.isEmpty()) return null
        return GitHubWorkflowTarget(
            owner = owner,
            repo = repo,
            branch = branch,
            workflowFile = workflow,
            token = token
        )
    }

    private fun seal(value: String): String =
        SEALED_PREFIX + Base64.encode(credentialCipher.encrypt(value.encodeToByteArray()))

    private fun unseal(value: String): String? {
        if (!value.startsWith(SEALED_PREFIX)) return value
        return runCatching {
            credentialCipher.decrypt(Base64.decode(value.removePrefix(SEALED_PREFIX)))
                .decodeToString()
        }.onFailure {
            SafeLog.w(TAG, "Could not decrypt the stored GitHub token", it)
        }.getOrNull()
    }

    companion object {
        private const val TAG = "RemoteDownloadRepo"
        private const val SEALED_PREFIX = "enc:v1:"

        /**
         * Accepts either raw INI-style `rclone.conf` text (which is automatically Base64-encoded)
         * or an already Base64-encoded string (stripping whitespace/newlines).
         */
        internal fun normalizeRcloneConfig(input: String): String {
            val trimmed = input.trim()
            val looksLikeIni = trimmed.lines().any { line ->
                val l = line.trim()
                l.startsWith("[") && l.endsWith("]") && l.length > 2
            } || trimmed.contains('=') && trimmed.contains('\n')
            return if (looksLikeIni) {
                Base64.encode(trimmed.encodeToByteArray())
            } else {
                trimmed.filterNot(Char::isWhitespace)
            }
        }
    }
}
