package com.drdisagree.teledrive.presentation.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.RemoteDownloader
import com.drdisagree.teledrive.domain.model.RemoteLinkKind
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.remote.components.RemoteConfigSheet
import com.drdisagree.teledrive.presentation.remote.components.RemoteRunCard
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.remote_advanced_options
import com.drdisagree.teledrive.resources.remote_configure
import com.drdisagree.teledrive.resources.remote_custom_filename
import com.drdisagree.teledrive.resources.remote_dest_gdrive
import com.drdisagree.teledrive.resources.remote_dest_telegram
import com.drdisagree.teledrive.resources.remote_downloads_title
import com.drdisagree.teledrive.resources.remote_encrypt_gdrive
import com.drdisagree.teledrive.resources.remote_no_runs
import com.drdisagree.teledrive.resources.remote_no_runs_subtitle
import com.drdisagree.teledrive.resources.remote_not_configured_subtitle
import com.drdisagree.teledrive.resources.remote_not_configured_title
import com.drdisagree.teledrive.resources.remote_paste_link
import com.drdisagree.teledrive.resources.remote_recent_runs
import com.drdisagree.teledrive.resources.remote_refresh
import com.drdisagree.teledrive.resources.remote_run_cancel
import com.drdisagree.teledrive.resources.remote_run_cancel_confirm
import com.drdisagree.teledrive.resources.remote_run_cancel_title
import com.drdisagree.teledrive.resources.remote_start_download
import com.drdisagree.teledrive.resources.remote_url_placeholder
import com.drdisagree.teledrive.resources.remote_ytdlp_format
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun RemoteDownloadsScreen(
    onBack: () -> Unit,
    initialUrl: String? = null,
    viewModel: RemoteDownloadsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val urlOpener = LocalUrlOpener.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    var showConfig by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var pendingCancel by remember { mutableStateOf<RemoteDownloadRun?>(null) }

    CollectSnackbarMessages(viewModel.messages, snackbarHostState)

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            viewModel.onUrlChange(initialUrl)
        }
    }

    LaunchedEffect(state.config.isConfigured, state.activeRunCount > 0) {
        if (!state.config.isConfigured) return@LaunchedEffect
        val pollMs = if (state.activeRunCount > 0) {
            RemoteDownloadsViewModel.ACTIVE_POLL_INTERVAL_MS
        } else {
            RemoteDownloadsViewModel.IDLE_POLL_INTERVAL_MS
        }
        while (isActive) {
            delay(pollMs)
            viewModel.refreshRuns(silent = true)
        }
    }

    if (showConfig) {
        RemoteConfigSheet(
            config = state.config,
            testingConnection = state.testingConnection,
            connectionTestResult = state.connectionTestResult,
            onSave = viewModel::saveConfig,
            onClearToken = viewModel::clearToken,
            onDismiss = {
                showConfig = false
                viewModel.clearConnectionTestResult()
            }
        )
    }

    pendingCancel?.let { run ->
        ConfirmDialog(
            title = stringResource(Res.string.remote_run_cancel_title),
            message = stringResource(Res.string.remote_run_cancel_confirm, run.runNumber),
            confirmLabel = stringResource(Res.string.remote_run_cancel),
            destructive = true,
            onConfirm = {
                pendingCancel = null
                viewModel.cancelRun(run.id)
            },
            onDismiss = { pendingCancel = null }
        )
    }

    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = {
                    GlassToolbarTitle { Text(stringResource(Res.string.remote_downloads_title)) }
                },
                navigationIcon = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.common_back)) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.common_back)
                                )
                            }
                        }
                    }
                },
                actions = {
                    GlassToolbarItem {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.config.isConfigured) {
                                IconTooltip(label = stringResource(Res.string.remote_refresh)) {
                                    IconButton(
                                        onClick = { viewModel.refreshRuns() },
                                        enabled = !state.loadingRuns
                                    ) {
                                        if (state.loadingRuns) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                Icons.Filled.Refresh,
                                                contentDescription = stringResource(Res.string.remote_refresh)
                                            )
                                        }
                                    }
                                }
                            }
                            IconTooltip(label = stringResource(Res.string.remote_configure)) {
                                IconButton(onClick = { showConfig = true }) {
                                    Icon(
                                        Icons.Filled.Settings,
                                        contentDescription = stringResource(Res.string.remote_configure)
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding.add(horizontal = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.configLoaded && !state.config.isConfigured) {
                    item(key = "setup-banner") {
                        SetupPromptCard(onConfigure = { showConfig = true })
                    }
                }

                item(key = "composer") {
                    ComposerCard(
                        state = state,
                        showAdvanced = showAdvanced,
                        onToggleAdvanced = { showAdvanced = !showAdvanced },
                        onPaste = {
                            scope.launch {
                                val text = readPlainTextClipEntry(clipboard.getClipEntry())
                                if (!text.isNullOrBlank()) viewModel.onUrlChange(text.trim())
                            }
                        },
                        onUrlChange = viewModel::onUrlChange,
                        onDestinationChange = viewModel::onDestinationChange,
                        onDownloaderChange = viewModel::onDownloaderChange,
                        onCustomFilenameChange = viewModel::onCustomFilenameChange,
                        onEncryptGdriveChange = viewModel::onEncryptGdriveChange,
                        onYtDlpFormatChange = viewModel::onYtDlpFormatChange,
                        onDispatch = viewModel::dispatch
                    )
                }

                if (state.config.isConfigured) {
                    item(key = "runs-header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(Res.string.remote_recent_runs),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${state.config.githubOwner}/${state.config.githubRepo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    state.runsError?.let { error ->
                        item(key = "runs-error") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (state.runs.isEmpty() && !state.loadingRuns && state.runsError == null) {
                        item(key = "runs-empty") {
                            EmptyState(
                                icon = Icons.Outlined.CloudOff,
                                title = stringResource(Res.string.remote_no_runs),
                                description = stringResource(Res.string.remote_no_runs_subtitle)
                            )
                        }
                    } else {
                        items(state.runs, key = { it.id }) { run ->
                            RemoteRunCard(
                                run = run,
                                cancelling = state.cancellingRunId == run.id,
                                onCancel = { pendingCancel = run },
                                onOpenLogs = { urlOpener.open(run.htmlUrl) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
            VerticalScrollbar(
                listState,
                PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding()
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupPromptCard(onConfigure: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.remote_not_configured_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = stringResource(Res.string.remote_not_configured_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            OutlinedButton(
                onClick = onConfigure,
                shapes = ButtonDefaults.shapes()
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.remote_configure))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ComposerCard(
    state: RemoteDownloadsUiState,
    showAdvanced: Boolean,
    onToggleAdvanced: () -> Unit,
    onPaste: () -> Unit,
    onUrlChange: (String) -> Unit,
    onDestinationChange: (RemoteDestination) -> Unit,
    onDownloaderChange: (RemoteDownloader) -> Unit,
    onCustomFilenameChange: (String) -> Unit,
    onEncryptGdriveChange: (Boolean) -> Unit,
    onYtDlpFormatChange: (String) -> Unit,
    onDispatch: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                label = { Text(stringResource(Res.string.remote_url_placeholder)) },
                supportingText = {
                    val hint = when {
                        state.url.isBlank() ->
                            "Supports magnet:, .torrent, direct HTTP/HTTPS/FTP URLs, and YouTube/media links."
                        state.detectedKind == RemoteLinkKind.INVALID ->
                            "Enter a URL starting with magnet:, http://, https://, or ftp://."
                        else -> "Detected: ${linkKindLabel(state.detectedKind)} • Suggested engine: ${downloaderLabel(state.suggestedDownloader)}"
                    }
                    Text(
                        text = hint,
                        color = if (state.url.isNotBlank() && state.detectedKind == RemoteLinkKind.INVALID) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                isError = state.url.isNotBlank() && state.detectedKind == RemoteLinkKind.INVALID,
                minLines = 2,
                maxLines = 4,
                trailingIcon = {
                    IconTooltip(label = stringResource(Res.string.remote_paste_link)) {
                        IconButton(onClick = onPaste) {
                            Icon(
                                Icons.Filled.ContentPaste,
                                contentDescription = stringResource(Res.string.remote_paste_link)
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                val destinations = RemoteDestination.entries
                destinations.forEachIndexed { index, dest ->
                    ToggleButton(
                        checked = state.destination == dest,
                        onCheckedChange = { onDestinationChange(dest) },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            destinations.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        }
                    ) {
                        Icon(
                            imageVector = if (dest == RemoteDestination.TELEGRAM) {
                                Icons.Filled.Send
                            } else {
                                Icons.Filled.CloudDone
                            },
                            contentDescription = null,
                            modifier = Modifier.size(ToggleButtonDefaults.IconSize)
                        )
                        Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                        Text(
                            stringResource(
                                if (dest == RemoteDestination.TELEGRAM) {
                                    Res.string.remote_dest_telegram
                                } else {
                                    Res.string.remote_dest_gdrive
                                }
                            )
                        )
                    }
                }
            }

            if (state.destination == RemoteDestination.GDRIVE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.remote_encrypt_gdrive),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.encryptGdrive,
                        onCheckedChange = onEncryptGdriveChange
                    )
                }
            }

            TextButton(onClick = onToggleAdvanced) {
                Text(stringResource(Res.string.remote_advanced_options))
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (showAdvanced) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RemoteDownloader.entries.forEach { engine ->
                            FilterChip(
                                selected = state.downloader == engine,
                                onClick = { onDownloaderChange(engine) },
                                label = { Text(downloaderLabel(engine)) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.customFilename,
                        onValueChange = onCustomFilenameChange,
                        label = { Text(stringResource(Res.string.remote_custom_filename)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.downloader == RemoteDownloader.YT_DLP ||
                        state.detectedKind == RemoteLinkKind.MEDIA
                    ) {
                        OutlinedTextField(
                            value = state.ytDlpFormat,
                            onValueChange = onYtDlpFormatChange,
                            label = { Text(stringResource(Res.string.remote_ytdlp_format)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Button(
                onClick = onDispatch,
                enabled = state.canDispatch,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.dispatching) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(
                        Icons.Filled.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(Res.string.remote_start_download))
            }
        }
    }
}

private fun linkKindLabel(kind: RemoteLinkKind): String = when (kind) {
    RemoteLinkKind.MAGNET -> "Magnet link"
    RemoteLinkKind.TORRENT -> "Torrent file"
    RemoteLinkKind.MEDIA -> "Media / video link"
    RemoteLinkKind.DIRECT -> "Direct download"
    RemoteLinkKind.INVALID -> "Invalid"
}

private fun downloaderLabel(downloader: RemoteDownloader): String = when (downloader) {
    RemoteDownloader.AUTO -> "Auto"
    RemoteDownloader.ARIA2 -> "aria2c"
    RemoteDownloader.YT_DLP -> "yt-dlp"
}
