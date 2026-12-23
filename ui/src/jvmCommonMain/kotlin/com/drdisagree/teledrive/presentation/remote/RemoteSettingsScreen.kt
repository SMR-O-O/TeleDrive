package com.drdisagree.teledrive.presentation.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.GitHubSecretInfo
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.domain.model.RemoteSecretSpec
import com.drdisagree.teledrive.domain.model.RemoteSecretsCatalog
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.remote_config_branch
import com.drdisagree.teledrive.resources.remote_config_clear_token
import com.drdisagree.teledrive.resources.remote_config_default_encrypt
import com.drdisagree.teledrive.resources.remote_config_owner
import com.drdisagree.teledrive.resources.remote_config_repo
import com.drdisagree.teledrive.resources.remote_config_save_test
import com.drdisagree.teledrive.resources.remote_config_subtitle
import com.drdisagree.teledrive.resources.remote_config_title
import com.drdisagree.teledrive.resources.remote_config_token
import com.drdisagree.teledrive.resources.remote_config_token_hint_saved
import com.drdisagree.teledrive.resources.remote_config_workflow
import com.drdisagree.teledrive.resources.remote_refresh
import com.drdisagree.teledrive.resources.remote_secrets_delete_action
import com.drdisagree.teledrive.resources.remote_secrets_delete_confirm
import com.drdisagree.teledrive.resources.remote_secrets_delete_title
import com.drdisagree.teledrive.resources.remote_secrets_gdrive_group
import com.drdisagree.teledrive.resources.remote_secrets_sync_teledrive
import com.drdisagree.teledrive.resources.remote_secrets_telegram_group
import com.drdisagree.teledrive.resources.remote_secrets_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RemoteSettingsScreen(
    onBack: () -> Unit,
    viewModel: RemoteDownloadsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDeleteSecret by remember { mutableStateOf<String?>(null) }

    CollectSnackbarMessages(viewModel.messages, snackbarHostState)

    LaunchedEffect(state.config.isConfigured) {
        if (state.config.isConfigured) {
            viewModel.refreshSecrets()
        }
    }

    pendingDeleteSecret?.let { secretName ->
        ConfirmDialog(
            title = stringResource(Res.string.remote_secrets_delete_title),
            message = stringResource(Res.string.remote_secrets_delete_confirm, secretName),
            confirmLabel = stringResource(Res.string.remote_secrets_delete_action),
            destructive = true,
            onConfirm = {
                pendingDeleteSecret = null
                viewModel.deleteSecret(secretName)
            },
            onDismiss = { pendingDeleteSecret = null }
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
                    GlassToolbarTitle { Text(stringResource(Res.string.remote_config_title)) }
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
                    if (state.config.isConfigured) {
                        GlassToolbarItem {
                            IconTooltip(label = stringResource(Res.string.remote_refresh)) {
                                IconButton(
                                    onClick = viewModel::refreshSecrets,
                                    enabled = !state.loadingSecrets
                                ) {
                                    if (state.loadingSecrets) {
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
                    }
                }
            )
        }
    ) { padding ->
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding.add(horizontal = 16.dp, top = 12.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "connection") {
                    GitHubConnectionCard(
                        config = state.config,
                        testingConnection = state.testingConnection,
                        connectionTestResult = state.connectionTestResult,
                        onSave = { owner, repo, branch, workflow, token, encrypt, testAfterSave ->
                            viewModel.saveConfig(
                                owner = owner,
                                repo = repo,
                                branch = branch,
                                workflowFile = workflow,
                                newToken = token,
                                defaultDestination = state.config.defaultDestination,
                                encryptGdrive = encrypt,
                                testAfterSave = testAfterSave
                            )
                        },
                        onClearToken = viewModel::clearToken
                    )
                }

                item(key = "secrets-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(Res.string.remote_secrets_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (state.config.isConfigured) {
                                "Encrypted on this device using libsodium sealed box before uploading to GitHub Actions."
                            } else {
                                "Connect your GitHub repository above to manage runner secrets in-app."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.config.isConfigured) {
                    state.secretsError?.let { err ->
                        item(key = "secrets-error") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item(key = "telegram-secrets") {
                        SecretsGroupCard(
                            title = stringResource(Res.string.remote_secrets_telegram_group),
                            specs = RemoteSecretsCatalog.telegram,
                            existing = state.secrets,
                            busySecretName = state.busySecretName,
                            headerAction = {
                                if (state.teleDriveDefaults.availableCount > 0) {
                                    OutlinedButton(
                                        onClick = viewModel::syncTelegramDefaults,
                                        enabled = !state.syncingTelegramDefaults && state.busySecretName == null,
                                        shapes = ButtonDefaults.shapes(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        if (state.syncingTelegramDefaults) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else {
                                            Icon(
                                                Icons.Filled.Sync,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            stringResource(Res.string.remote_secrets_sync_teledrive),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            },
                            onSaveSecret = viewModel::saveSecret,
                            onDeleteSecret = { pendingDeleteSecret = it }
                        )
                    }

                    item(key = "gdrive-secrets") {
                        SecretsGroupCard(
                            title = stringResource(Res.string.remote_secrets_gdrive_group),
                            specs = RemoteSecretsCatalog.gdrive,
                            existing = state.secrets,
                            busySecretName = state.busySecretName,
                            headerAction = null,
                            onSaveSecret = viewModel::saveSecret,
                            onDeleteSecret = { pendingDeleteSecret = it }
                        )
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
private fun GitHubConnectionCard(
    config: RemoteDownloadConfig,
    testingConnection: Boolean,
    connectionTestResult: ConnectionTestState?,
    onSave: (
        owner: String,
        repo: String,
        branch: String,
        workflowFile: String,
        newToken: String?,
        encryptGdrive: Boolean,
        testAfterSave: Boolean
    ) -> Unit,
    onClearToken: () -> Unit
) {
    var owner by remember(config.githubOwner) { mutableStateOf(config.githubOwner) }
    var repo by remember(config.githubRepo) { mutableStateOf(config.githubRepo) }
    var branch by remember(config.githubBranch) { mutableStateOf(config.githubBranch) }
    var workflowFile by remember(config.workflowFile) { mutableStateOf(config.workflowFile) }
    var token by remember { mutableStateOf("") }
    var tokenVisible by remember { mutableStateOf(false) }
    var encryptGdrive by remember(config.encryptGdrive) { mutableStateOf(config.encryptGdrive) }

    val valid = owner.isNotBlank() &&
        repo.isNotBlank() &&
        branch.isNotBlank() &&
        workflowFile.isNotBlank() &&
        (config.hasToken || token.isNotBlank())

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.remote_config_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = owner,
                    onValueChange = { owner = it },
                    label = { Text(stringResource(Res.string.remote_config_owner)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = repo,
                    onValueChange = { repo = it },
                    label = { Text(stringResource(Res.string.remote_config_repo)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text(stringResource(Res.string.remote_config_branch)) },
                    singleLine = true,
                    modifier = Modifier.weight(0.45f)
                )
                OutlinedTextField(
                    value = workflowFile,
                    onValueChange = { workflowFile = it },
                    label = { Text(stringResource(Res.string.remote_config_workflow)) },
                    singleLine = true,
                    modifier = Modifier.weight(0.55f)
                )
            }

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text(stringResource(Res.string.remote_config_token)) },
                placeholder = if (config.hasToken) {
                    { Text(stringResource(Res.string.remote_config_token_hint_saved)) }
                } else {
                    null
                },
                supportingText = {
                    Text(
                        "Needs Actions: Read & write and Secrets: Read & write on your repo. Stored encrypted on device."
                    )
                },
                singleLine = true,
                visualTransformation = if (tokenVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            imageVector = if (tokenVisible) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.remote_config_default_encrypt),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Switch(checked = encryptGdrive, onCheckedChange = { encryptGdrive = it })
            }

            connectionTestResult?.let { result ->
                val ok = result is ConnectionTestState.Success
                Surface(
                    color = if (ok) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (ok) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.ErrorOutline
                            },
                            contentDescription = null,
                            tint = if (ok) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when (result) {
                                is ConnectionTestState.Success ->
                                    "Connected to workflow: ${result.workflowName}"
                                is ConnectionTestState.Failure -> result.message
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSave(
                            owner,
                            repo,
                            branch,
                            workflowFile,
                            token.takeIf { it.isNotBlank() },
                            encryptGdrive,
                            true
                        )
                        token = ""
                    },
                    enabled = valid && !testingConnection,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (testingConnection) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(Res.string.remote_config_save_test))
                }
                Button(
                    onClick = {
                        onSave(
                            owner,
                            repo,
                            branch,
                            workflowFile,
                            token.takeIf { it.isNotBlank() },
                            encryptGdrive,
                            false
                        )
                        token = ""
                    },
                    enabled = valid,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(Res.string.common_save))
                }
            }

            if (config.hasToken) {
                TextButton(
                    onClick = onClearToken,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        stringResource(Res.string.remote_config_clear_token),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SecretsGroupCard(
    title: String,
    specs: List<RemoteSecretSpec>,
    existing: Map<String, GitHubSecretInfo>,
    busySecretName: String?,
    headerAction: (@Composable () -> Unit)?,
    onSaveSecret: (name: String, value: String, onSaved: () -> Unit) -> Unit,
    onDeleteSecret: (name: String) -> Unit
) {
    val configuredCount = specs.count { it.name in existing }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "$configuredCount of ${specs.size} configured",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                headerAction?.invoke()
            }

            specs.forEach { spec ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SecretRow(
                    spec = spec,
                    info = existing[spec.name],
                    busy = busySecretName == spec.name,
                    anyBusy = busySecretName != null,
                    onSave = { value, clearInput -> onSaveSecret(spec.name, value, clearInput) },
                    onDelete = { onDeleteSecret(spec.name) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SecretRow(
    spec: RemoteSecretSpec,
    info: GitHubSecretInfo?,
    busy: Boolean,
    anyBusy: Boolean,
    onSave: (value: String, onSaved: () -> Unit) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(spec.multiline) }
    val configured = info != null

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = spec.label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = spec.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = if (configured) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = if (configured) "Set" else if (spec.required) "Required" else "Optional",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (configured) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = buildString {
                        append(spec.helper)
                        if (info != null && info.updatedAt.isNotBlank()) {
                            append(" Updated: ")
                            append(info.updatedAt.replace('T', ' ').removeSuffix("Z").take(16))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(if (configured) "Replace value" else "Enter value") },
                    singleLine = !spec.multiline,
                    minLines = if (spec.multiline) 3 else 1,
                    maxLines = if (spec.multiline) 8 else 1,
                    visualTransformation = if (visible || spec.multiline) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = if (!spec.multiline) {
                        {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    imageVector = if (visible) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = null
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (configured) {
                        TextButton(
                            onClick = onDelete,
                            enabled = !anyBusy
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(Res.string.remote_secrets_delete_action),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        onClick = {
                            onSave(draft) {
                                draft = ""
                                expanded = false
                            }
                        },
                        enabled = draft.isNotBlank() && !anyBusy,
                        shapes = ButtonDefaults.shapes()
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (configured) "Update" else stringResource(Res.string.common_save))
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
