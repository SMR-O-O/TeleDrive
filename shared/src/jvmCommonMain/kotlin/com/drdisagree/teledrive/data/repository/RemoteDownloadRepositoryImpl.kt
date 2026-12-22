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
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.repository.RemoteDownloadRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.io.encoding.Base64

class RemoteDownloadRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val credentialCipher: CredentialCipher,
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

    private companion object {
        const val TAG = "RemoteDownloadRepo"
        const val SEALED_PREFIX = "enc:v1:"
    }
}
