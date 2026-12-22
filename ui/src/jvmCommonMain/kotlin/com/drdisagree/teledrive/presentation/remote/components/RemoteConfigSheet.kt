package com.drdisagree.teledrive.presentation.remote.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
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
import com.drdisagree.teledrive.domain.model.RemoteDestination
import com.drdisagree.teledrive.domain.model.RemoteDownloadConfig
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassModalBottomSheet
import com.drdisagree.teledrive.presentation.remote.ConnectionTestState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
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
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RemoteConfigSheet(
    config: RemoteDownloadConfig,
    testingConnection: Boolean,
    connectionTestResult: ConnectionTestState?,
    onSave: (
        owner: String,
        repo: String,
        branch: String,
        workflowFile: String,
        newToken: String?,
        defaultDestination: RemoteDestination,
        encryptGdrive: Boolean,
        testAfterSave: Boolean
    ) -> Unit,
    onClearToken: () -> Unit,
    onDismiss: () -> Unit
) {
    var owner by remember(config.githubOwner) { mutableStateOf(config.githubOwner) }
    var repo by remember(config.githubRepo) { mutableStateOf(config.githubRepo) }
    var branch by remember(config.githubBranch) { mutableStateOf(config.githubBranch) }
    var workflowFile by remember(config.workflowFile) { mutableStateOf(config.workflowFile) }
    var token by remember { mutableStateOf("") }
    var tokenVisible by remember { mutableStateOf(false) }
    var encryptGdrive by remember(config.encryptGdrive) { mutableStateOf(config.encryptGdrive) }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val valid = owner.isNotBlank() &&
        repo.isNotBlank() &&
        branch.isNotBlank() &&
        workflowFile.isNotBlank() &&
        (config.hasToken || token.isNotBlank())

    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        FocusRingHost {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.remote_config_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(Res.string.remote_config_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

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
                            if (config.hasToken) {
                                "Stored encrypted on device. Leave blank to keep existing token."
                            } else {
                                "Needs actions:write (or repo + workflow) permission. Stored encrypted on device."
                            }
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
                    Switch(
                        checked = encryptGdrive,
                        onCheckedChange = { encryptGdrive = it }
                    )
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

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Repository Secrets Needed",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "• Telegram: TELEGRAM_CHANNEL_ID + TELEGRAM_API_ID + TELEGRAM_API_HASH + TELEGRAM_SESSION (or TELEGRAM_BOT_TOKEN for ≤50 MB).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• Google Drive: RCLONE_CONFIG_BASE64 (optional: RCLONE_GDRIVE_REMOTE).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.hasToken) {
                        TextButton(onClick = onClearToken) {
                            Text(
                                stringResource(Res.string.remote_config_clear_token),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onDismiss,
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(stringResource(Res.string.common_cancel))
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
                                config.defaultDestination,
                                encryptGdrive,
                                true
                            )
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
                                config.defaultDestination,
                                encryptGdrive,
                                false
                            )
                            onDismiss()
                        },
                        enabled = valid,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.common_save))
                    }
                }
            }
        }
    }
}
