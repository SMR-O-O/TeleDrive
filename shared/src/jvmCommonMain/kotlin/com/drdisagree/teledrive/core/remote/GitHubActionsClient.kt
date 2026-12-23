package com.drdisagree.teledrive.core.remote

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.GitHubSecretInfo
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.RemoteRunStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

data class GitHubWorkflowTarget(
    val owner: String,
    val repo: String,
    val branch: String,
    val workflowFile: String,
    val token: String
)

class GitHubActionsClient(
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun verifyWorkflow(target: GitHubWorkflowTarget): AppResult<String> =
        withContext(Dispatchers.IO) {
            val path = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
                "/actions/workflows/${enc(target.workflowFile)}"
            when (val result = request("GET", path, target.token)) {
                is HttpResult.Ok -> runCatching {
                    val workflow = json.decodeFromString(WorkflowDto.serializer(), result.body)
                    workflow.name.ifBlank { target.workflowFile }
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Failure(AppError.Unknown(it.message)) }
                )

                is HttpResult.Err -> AppResult.Failure(result.error)
            }
        }

    suspend fun dispatchWorkflow(
        target: GitHubWorkflowTarget,
        request: RemoteDownloadRequest
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val path = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
            "/actions/workflows/${enc(target.workflowFile)}/dispatches"
        val inputs = buildMap {
            put("download_url", request.url.trim())
            put("destination", request.destination.wireValue)
            put("downloader", request.downloader.wireValue)
            if (request.customFilename.isNotBlank()) {
                put("custom_filename", request.customFilename.trim())
            }
            put("encrypt", request.encryptGdrive.toString())
            if (request.ytDlpFormat.isNotBlank()) {
                put("yt_dlp_format", request.ytDlpFormat.trim())
            }
        }
        val payload = json.encodeToString(
            DispatchBody.serializer(),
            DispatchBody(ref = target.branch, inputs = inputs)
        )
        when (val result = this@GitHubActionsClient.request("POST", path, target.token, payload)) {
            is HttpResult.Ok -> AppResult.Success(Unit)
            is HttpResult.Err -> AppResult.Failure(result.error)
        }
    }

    suspend fun listRuns(
        target: GitHubWorkflowTarget,
        limit: Int = 20
    ): AppResult<List<RemoteDownloadRun>> = withContext(Dispatchers.IO) {
        val clamped = limit.coerceIn(1, 50)
        val path = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
            "/actions/workflows/${enc(target.workflowFile)}/runs?per_page=$clamped"
        val body = when (val result = request("GET", path, target.token)) {
            is HttpResult.Ok -> result.body
            is HttpResult.Err -> return@withContext AppResult.Failure(result.error)
        }
        val dto = runCatching {
            json.decodeFromString(WorkflowRunsResponse.serializer(), body)
        }.getOrElse {
            SafeLog.w(TAG, "Failed to parse workflow runs response", it)
            return@withContext AppResult.Failure(AppError.Unknown(it.message))
        }

        val runs = dto.workflowRuns.map { run ->
            val mappedStatus = mapStatus(run.status, run.conclusion)
            val stepProgress = if (mappedStatus == RemoteRunStatus.IN_PROGRESS ||
                mappedStatus == RemoteRunStatus.QUEUED
            ) {
                fetchStepProgress(target, run.id)
            } else {
                null
            }
            RemoteDownloadRun(
                id = run.id,
                runNumber = run.runNumber,
                title = run.displayTitle.ifBlank { run.name.ifBlank { "Run #${run.runNumber}" } },
                status = mappedStatus,
                conclusion = run.conclusion,
                currentStep = stepProgress?.currentStep,
                completedSteps = stepProgress?.completed ?: 0,
                totalSteps = stepProgress?.total ?: 0,
                htmlUrl = run.htmlUrl,
                createdAt = run.createdAt,
                updatedAt = run.updatedAt
            )
        }
        AppResult.Success(runs)
    }

    suspend fun cancelRun(target: GitHubWorkflowTarget, runId: Long): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val path = "/repos/${enc(target.owner)}/${enc(target.repo)}/actions/runs/$runId/cancel"
            when (val result = request("POST", path, target.token, body = "")) {
                is HttpResult.Ok -> AppResult.Success(Unit)
                is HttpResult.Err -> AppResult.Failure(result.error)
            }
        }

    suspend fun listSecrets(target: GitHubWorkflowTarget): AppResult<List<GitHubSecretInfo>> =
        withContext(Dispatchers.IO) {
            val path = "/repos/${enc(target.owner)}/${enc(target.repo)}/actions/secrets?per_page=100"
            val body = when (val result = request("GET", path, target.token)) {
                is HttpResult.Ok -> result.body
                is HttpResult.Err -> return@withContext AppResult.Failure(result.error)
            }
            runCatching {
                json.decodeFromString(SecretsListResponse.serializer(), body)
                    .secrets
                    .map { GitHubSecretInfo(name = it.name, updatedAt = it.updatedAt) }
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = {
                    SafeLog.w(TAG, "Failed to parse GitHub secrets list", it)
                    AppResult.Failure(AppError.Unknown(it.message))
                }
            )
        }

    suspend fun putSecret(
        target: GitHubWorkflowTarget,
        secretName: String,
        plaintextValue: String
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        val keyPath = "/repos/${enc(target.owner)}/${enc(target.repo)}/actions/secrets/public-key"
        val keyBody = when (val keyResult = request("GET", keyPath, target.token)) {
            is HttpResult.Ok -> keyResult.body
            is HttpResult.Err -> return@withContext AppResult.Failure(keyResult.error)
        }
        val publicKey = runCatching {
            json.decodeFromString(PublicKeyDto.serializer(), keyBody)
        }.getOrElse {
            SafeLog.w(TAG, "Failed to parse repository public key", it)
            return@withContext AppResult.Failure(AppError.Unknown(it.message))
        }
        val encrypted = runCatching {
            GitHubSealedBox.seal(plaintextValue, publicKey.key)
        }.getOrElse {
            SafeLog.w(TAG, "Failed to encrypt secret for GitHub Actions", it)
            return@withContext AppResult.Failure(AppError.EncryptionFailure("github_secret"))
        }
        val secretPath = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
            "/actions/secrets/${enc(secretName)}"
        val payload = json.encodeToString(
            PutSecretBody.serializer(),
            PutSecretBody(encryptedValue = encrypted, keyId = publicKey.keyId)
        )
        when (val result = request("PUT", secretPath, target.token, payload)) {
            is HttpResult.Ok -> AppResult.Success(Unit)
            is HttpResult.Err -> AppResult.Failure(result.error)
        }
    }

    suspend fun deleteSecret(target: GitHubWorkflowTarget, secretName: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            val path = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
                "/actions/secrets/${enc(secretName)}"
            when (val result = request("DELETE", path, target.token)) {
                is HttpResult.Ok -> AppResult.Success(Unit)
                is HttpResult.Err -> AppResult.Failure(result.error)
            }
        }

    private fun fetchStepProgress(target: GitHubWorkflowTarget, runId: Long): StepProgress? {
        val path = "/repos/${enc(target.owner)}/${enc(target.repo)}" +
            "/actions/runs/$runId/jobs?per_page=10"
        val result = request("GET", path, target.token)
        if (result !is HttpResult.Ok) return null
        return runCatching {
            val jobs = json.decodeFromString(JobsResponse.serializer(), result.body).jobs
            val steps = jobs.flatMap { it.steps }
            if (steps.isEmpty()) return@runCatching null
            val activeStep = steps.firstOrNull { it.status == "in_progress" }
                ?: steps.firstOrNull { it.status == "queued" }
            val completed = steps.count { it.status == "completed" }
            StepProgress(
                currentStep = activeStep?.name,
                completed = completed,
                total = steps.size
            )
        }.getOrNull()
    }

    private fun mapStatus(status: String?, conclusion: String?): RemoteRunStatus =
        when (status?.lowercase()) {
            "queued", "waiting", "requested", "pending" -> RemoteRunStatus.QUEUED
            "in_progress" -> RemoteRunStatus.IN_PROGRESS
            "completed" -> when (conclusion?.lowercase()) {
                "success" -> RemoteRunStatus.COMPLETED
                "cancelled" -> RemoteRunStatus.CANCELLED
                "failure", "timed_out", "action_required", "startup_failure" -> RemoteRunStatus.FAILED
                "skipped", "neutral" -> RemoteRunStatus.COMPLETED
                else -> RemoteRunStatus.UNKNOWN
            }
            else -> RemoteRunStatus.UNKNOWN
        }

    private fun request(
        method: String,
        path: String,
        token: String,
        body: String? = null
    ): HttpResult {
        val url = "${baseUrl.trimEnd('/')}$path"
        val connection = try {
            (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", API_VERSION)
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("User-Agent", USER_AGENT)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
        } catch (e: IOException) {
            SafeLog.w(TAG, "GitHub API connection failed for $method", e)
            return HttpResult.Err(AppError.NetworkUnavailable)
        }

        return try {
            if (body != null) {
                connection.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                HttpResult.Ok(text)
            } else {
                val message = extractErrorMessage(text) ?: "HTTP $code"
                SafeLog.w(TAG, "GitHub API $method failed with HTTP $code: $message")
                HttpResult.Err(mapHttpError(code, message, connection.getHeaderField("Retry-After")))
            }
        } catch (e: IOException) {
            SafeLog.w(TAG, "GitHub API $method I/O error", e)
            HttpResult.Err(AppError.NetworkUnavailable)
        } finally {
            connection.disconnect()
        }
    }

    private fun extractErrorMessage(body: String): String? =
        if (body.isBlank()) null
        else runCatching {
            json.decodeFromString(GitHubErrorDto.serializer(), body).message
        }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun mapHttpError(code: Int, message: String, retryAfter: String?): AppError =
        when (code) {
            HttpURLConnection.HTTP_UNAUTHORIZED -> AppError.AuthenticationFailed(message)
            HttpURLConnection.HTTP_FORBIDDEN -> {
                if (message.contains("rate limit", ignoreCase = true)) {
                    AppError.RateLimited(retryAfter?.toIntOrNull() ?: 60)
                } else {
                    AppError.AuthenticationFailed(message)
                }
            }
            HttpURLConnection.HTTP_NOT_FOUND -> AppError.NotFound
            429 -> AppError.RateLimited(retryAfter?.toIntOrNull() ?: 60)
            else -> AppError.Unknown(message)
        }

    private fun enc(segment: String): String =
        URLEncoder.encode(segment.trim(), "UTF-8").replace("+", "%20")

    private sealed interface HttpResult {
        data class Ok(val body: String) : HttpResult
        data class Err(val error: AppError) : HttpResult
    }

    private data class StepProgress(
        val currentStep: String?,
        val completed: Int,
        val total: Int
    )

    @Serializable
    private data class DispatchBody(
        val ref: String,
        val inputs: Map<String, String>
    )

    @Serializable
    private data class WorkflowDto(
        val name: String = ""
    )

    @Serializable
    private data class WorkflowRunsResponse(
        @SerialName("workflow_runs") val workflowRuns: List<WorkflowRunDto> = emptyList()
    )

    @Serializable
    private data class WorkflowRunDto(
        val id: Long,
        @SerialName("run_number") val runNumber: Int = 0,
        val name: String = "",
        @SerialName("display_title") val displayTitle: String = "",
        val status: String? = null,
        val conclusion: String? = null,
        @SerialName("html_url") val htmlUrl: String = "",
        @SerialName("created_at") val createdAt: String = "",
        @SerialName("updated_at") val updatedAt: String = ""
    )

    @Serializable
    private data class JobsResponse(
        val jobs: List<JobDto> = emptyList()
    )

    @Serializable
    private data class JobDto(
        val steps: List<StepDto> = emptyList()
    )

    @Serializable
    private data class StepDto(
        val name: String = "",
        val status: String = "",
        val conclusion: String? = null
    )

    @Serializable
    private data class GitHubErrorDto(
        val message: String? = null
    )

    @Serializable
    private data class SecretsListResponse(
        val secrets: List<SecretDto> = emptyList()
    )

    @Serializable
    private data class SecretDto(
        val name: String,
        @SerialName("updated_at") val updatedAt: String = ""
    )

    @Serializable
    private data class PublicKeyDto(
        @SerialName("key_id") val keyId: String,
        val key: String
    )

    @Serializable
    private data class PutSecretBody(
        @SerialName("encrypted_value") val encryptedValue: String,
        @SerialName("key_id") val keyId: String
    )

    private companion object {
        const val TAG = "GitHubActionsClient"
        const val DEFAULT_BASE_URL = "https://api.github.com"
        const val API_VERSION = "2022-11-28"
        const val USER_AGENT = "TeleDrive"
        const val TIMEOUT_MS = 15_000
    }
}
