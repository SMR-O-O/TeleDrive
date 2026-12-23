package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.GitHubSecretInfo
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.TeleDriveTelegramDefaults
import kotlinx.coroutines.flow.Flow

interface RemoteDownloadRepository {

    fun observeConfig(): Flow<RemoteDownloadConfig>

    /**
     * Persists GitHub Actions settings. Pass a null [token] to keep the previously saved token;
     * pass an empty string only if calling [clearToken] instead.
     */
    suspend fun saveConfig(
        owner: String,
        repo: String,
        branch: String,
        workflowFile: String,
        token: String?,
        defaultDestination: RemoteDestination,
        encryptGdrive: Boolean
    )

    suspend fun clearToken()

    suspend fun updateDefaults(destination: RemoteDestination, encryptGdrive: Boolean)

    suspend fun testConnection(): AppResult<String>

    suspend fun dispatch(request: RemoteDownloadRequest): AppResult<Unit>

    suspend fun fetchRuns(limit: Int = 20): AppResult<List<RemoteDownloadRun>>

    suspend fun cancelRun(runId: Long): AppResult<Unit>

    suspend fun listSecrets(): AppResult<List<GitHubSecretInfo>>

    suspend fun putSecret(name: String, plaintextValue: String): AppResult<Unit>

    suspend fun deleteSecret(name: String): AppResult<Unit>

    suspend fun getTeleDriveTelegramDefaults(): TeleDriveTelegramDefaults

    suspend fun syncTelegramDefaultsToGitHub(): AppResult<Int>
}
