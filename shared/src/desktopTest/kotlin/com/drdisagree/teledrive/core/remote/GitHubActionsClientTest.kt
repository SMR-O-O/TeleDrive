package com.drdisagree.teledrive.core.remote

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadRequest
import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.model.RemoteRunStatus
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class GitHubActionsClientTest {

    private lateinit var server: HttpServer
    private lateinit var client: GitHubActionsClient
    private val target = GitHubWorkflowTarget(
        owner = "SMR-O-O",
        repo = "TeleDrive",
        branch = "master",
        workflowFile = "remote_download.yml",
        token = "test-token"
    )

    @Volatile
    private var lastAuth: String? = null

    @Volatile
    private var lastDispatchBody: String? = null

    @Volatile
    private var cancelledPath: String? = null

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/repos/SMR-O-O/TeleDrive/actions/workflows/remote_download.yml") { exchange ->
            lastAuth = exchange.requestHeaders.getFirst("Authorization")
            when {
                exchange.requestURI.path.endsWith("/dispatches") && exchange.requestMethod == "POST" -> {
                    lastDispatchBody = exchange.requestBody.bufferedReader().readText()
                    exchange.sendResponseHeaders(204, -1)
                }

                exchange.requestURI.path.endsWith("/runs") && exchange.requestMethod == "GET" -> {
                    respondJson(
                        exchange,
                        200,
                        """
                        {
                          "workflow_runs": [
                            {
                              "id": 101,
                              "run_number": 7,
                              "name": "Remote Download to Cloud",
                              "display_title": "Remote → telegram (auto)",
                              "status": "in_progress",
                              "conclusion": null,
                              "html_url": "https://github.com/SMR-O-O/TeleDrive/actions/runs/101",
                              "created_at": "2026-12-22T10:00:00Z",
                              "updated_at": "2026-12-22T10:01:00Z"
                            },
                            {
                              "id": 100,
                              "run_number": 6,
                              "name": "Remote Download to Cloud",
                              "display_title": "Remote → gdrive (aria2)",
                              "status": "completed",
                              "conclusion": "success",
                              "html_url": "https://github.com/SMR-O-O/TeleDrive/actions/runs/100",
                              "created_at": "2026-12-22T09:00:00Z",
                              "updated_at": "2026-12-22T09:05:00Z"
                            }
                          ]
                        }
                        """.trimIndent()
                    )
                }

                exchange.requestMethod == "GET" -> {
                    respondJson(exchange, 200, """{"name":"Remote Download to Cloud"}""")
                }

                else -> respondJson(exchange, 404, """{"message":"Not Found"}""")
            }
            exchange.close()
        }
        server.createContext("/repos/SMR-O-O/TeleDrive/actions/runs/101/jobs") { exchange ->
            respondJson(
                exchange,
                200,
                """
                {
                  "jobs": [
                    {
                      "steps": [
                        {"name": "Checkout", "status": "completed", "conclusion": "success"},
                        {"name": "Install tools", "status": "completed", "conclusion": "success"},
                        {"name": "Download media or file", "status": "in_progress", "conclusion": null},
                        {"name": "Upload to Telegram", "status": "queued", "conclusion": null}
                      ]
                    }
                  ]
                }
                """.trimIndent()
            )
            exchange.close()
        }
        server.createContext("/repos/SMR-O-O/TeleDrive/actions/runs/101/cancel") { exchange ->
            cancelledPath = exchange.requestURI.path
            respondJson(exchange, 202, "{}")
            exchange.close()
        }
        server.createContext("/repos/SMR-O-O/TeleDrive/actions/secrets") { exchange ->
            when {
                exchange.requestURI.path.endsWith("/public-key") && exchange.requestMethod == "GET" -> {
                    respondJson(
                        exchange,
                        200,
                        """{"key_id":"key-42","key":"B6N8vBQgk8i3VdwbcOhstCY3StFqqFPtC9/AsrhtHHw="}"""
                    )
                }

                exchange.requestMethod == "GET" -> {
                    respondJson(
                        exchange,
                        200,
                        """{"total_count":1,"secrets":[{"name":"TELEGRAM_CHANNEL_ID","updated_at":"2026-12-22T10:00:00Z"}]}"""
                    )
                }

                exchange.requestMethod == "PUT" -> {
                    lastDispatchBody = exchange.requestBody.bufferedReader().readText()
                    exchange.sendResponseHeaders(201, -1)
                }

                exchange.requestMethod == "DELETE" -> {
                    cancelledPath = exchange.requestURI.path
                    exchange.sendResponseHeaders(204, -1)
                }

                else -> respondJson(exchange, 404, """{"message":"Not Found"}""")
            }
            exchange.close()
        }
        server.start()
        client = GitHubActionsClient(baseUrl = "http://127.0.0.1:${server.address.port}")
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun verifyWorkflowReturnsNameAndSendsBearerToken() = runBlocking {
        val result = client.verifyWorkflow(target)
        assertEquals(AppResult.Success("Remote Download to Cloud"), result)
        assertEquals("Bearer test-token", lastAuth)
    }

    @Test
    fun dispatchWorkflowSendsExpectedInputs() = runBlocking {
        val request = RemoteDownloadRequest(
            url = "https://example.com/archive.zip",
            destination = RemoteDestination.GDRIVE,
            downloader = RemoteDownloader.ARIA2,
            customFilename = "backup.zip",
            encryptGdrive = true
        )
        val result = client.dispatchWorkflow(target, request)
        assertTrue(result is AppResult.Success)
        val body = lastDispatchBody.orEmpty()
        assertTrue(body.contains("\"ref\":\"master\""))
        assertTrue(body.contains("\"download_url\":\"https://example.com/archive.zip\""))
        assertTrue(body.contains("\"destination\":\"gdrive\""))
        assertTrue(body.contains("\"downloader\":\"aria2\""))
        assertTrue(body.contains("\"custom_filename\":\"backup.zip\""))
        assertTrue(body.contains("\"encrypt\":\"true\""))
    }

    @Test
    fun listRunsParsesStatusAndFetchesStepProgressForActiveRun() = runBlocking {
        val result = client.listRuns(target, limit = 10)
        assertTrue(result is AppResult.Success)
        val runs = (result as AppResult.Success).value
        assertEquals(2, runs.size)

        val active = runs[0]
        assertEquals(RemoteRunStatus.IN_PROGRESS, active.status)
        assertEquals("Download media or file", active.currentStep)
        assertEquals(2, active.completedSteps)
        assertEquals(4, active.totalSteps)
        assertEquals(0.5f, active.progressFraction ?: -1f, 0.001f)

        val completed = runs[1]
        assertEquals(RemoteRunStatus.COMPLETED, completed.status)
        assertEquals(null, completed.currentStep)
    }

    @Test
    fun cancelRunPostsToCancelEndpoint() = runBlocking {
        val result = client.cancelRun(target, 101L)
        assertTrue(result is AppResult.Success)
        assertEquals("/repos/SMR-O-O/TeleDrive/actions/runs/101/cancel", cancelledPath)
    }

    @Test
    fun listPutAndDeleteSecretsUseSealedBoxPayload() = runBlocking {
        val listResult = client.listSecrets(target)
        assertTrue(listResult is AppResult.Success)
        val secrets = (listResult as AppResult.Success).value
        assertEquals(1, secrets.size)
        assertEquals("TELEGRAM_CHANNEL_ID", secrets[0].name)

        val putResult = client.putSecret(target, "TELEGRAM_BOT_TOKEN", "123456:ABCDEF")
        assertTrue(putResult is AppResult.Success)
        val body = lastDispatchBody.orEmpty()
        assertTrue(body.contains("\"key_id\":\"key-42\""))
        assertTrue(body.contains("\"encrypted_value\":\""))

        val deleteResult = client.deleteSecret(target, "TELEGRAM_BOT_TOKEN")
        assertTrue(deleteResult is AppResult.Success)
        assertEquals("/repos/SMR-O-O/TeleDrive/actions/secrets/TELEGRAM_BOT_TOKEN", cancelledPath)
    }

    @Test
    fun mapsUnauthorizedError() = runBlocking {
        val authServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        authServer.createContext("/") { exchange ->
            respondJson(exchange, 401, """{"message":"Bad credentials"}""")
            exchange.close()
        }
        authServer.start()
        try {
            val failingClient = GitHubActionsClient(baseUrl = "http://127.0.0.1:${authServer.address.port}")
            val result = failingClient.verifyWorkflow(target)
            assertTrue(result is AppResult.Failure)
            val error = (result as AppResult.Failure).error
            assertTrue(error is AppError.AuthenticationFailed)
            assertEquals("Bad credentials", (error as AppError.AuthenticationFailed).reason)
        } finally {
            authServer.stop(0)
        }
    }

    private fun respondJson(
        exchange: com.sun.net.httpserver.HttpExchange,
        code: Int,
        body: String
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
