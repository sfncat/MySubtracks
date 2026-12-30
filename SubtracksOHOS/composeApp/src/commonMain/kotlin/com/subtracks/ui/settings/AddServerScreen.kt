package com.subtracks.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.actions_cancel
import com.subtracks.resources.actions_delete
import com.subtracks.resources.active_server_delete_error
import com.subtracks.resources.active_server_hint
import com.subtracks.resources.add_server_intro
import com.subtracks.resources.connection_failed
import com.subtracks.resources.connection_ok
import com.subtracks.resources.connection_token_fallback
import com.subtracks.resources.delete_server_body
import com.subtracks.resources.delete_server_title
import com.subtracks.resources.edit_server_intro
import com.subtracks.resources.navigation_back
import com.subtracks.resources.required
import com.subtracks.resources.save_failed
import com.subtracks.resources.server_address_placeholder
import com.subtracks.resources.settings_servers_actions_add
import com.subtracks.resources.settings_servers_actions_delete
import com.subtracks.resources.settings_servers_actions_edit
import com.subtracks.resources.settings_servers_actions_save
import com.subtracks.resources.settings_servers_actions_test_connection
import com.subtracks.resources.settings_servers_fields_address
import com.subtracks.resources.settings_servers_fields_name
import com.subtracks.resources.settings_servers_fields_password
import com.subtracks.resources.settings_servers_fields_username
import com.subtracks.resources.token_authentication
import com.subtracks.resources.token_authentication_hint
import com.subtracks.ui.components.AppIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class AddSourceMessage {
    None,
    ConnectionOk,
    TokenFallback,
    ConnectionFailed,
    SaveFailed,
    ActiveDeleteError,
}

@Composable
fun AddServerScreen(
    container: AppContainer,
    sourceId: Long?,
    onSaved: () -> Unit,
    onBack: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val sources by container.sourceRepository.sources.collectAsState()
    val isEditing = sourceId != null
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var useTokenAuth by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var addressError by remember { mutableStateOf(false) }
    var messageKind by remember { mutableStateOf(AddSourceMessage.None) }
    var messageDetail by remember { mutableStateOf<String?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }

    val canDelete = sourceId != null && sources.any { it.id == sourceId && !it.isActive }

    LaunchedEffect(sourceId) {
        if (sourceId != null) {
            val config = container.sourceRepository.sourceConfigOnce(sourceId)
            if (config != null) {
                name = config.name
                address = config.address
                username = config.username
                password = config.password
                useTokenAuth = config.useTokenAuth
            }
        }
    }

    val message: String? = when (messageKind) {
        AddSourceMessage.None -> null
        AddSourceMessage.ConnectionOk -> stringResource(Res.string.connection_ok)
        AddSourceMessage.TokenFallback -> stringResource(Res.string.connection_token_fallback)
        AddSourceMessage.ConnectionFailed -> stringResource(Res.string.connection_failed, messageDetail.orEmpty())
        AddSourceMessage.SaveFailed -> stringResource(Res.string.save_failed, messageDetail.orEmpty())
        AddSourceMessage.ActiveDeleteError -> stringResource(Res.string.active_server_delete_error)
    }
    val messageIsError =
        messageKind == AddSourceMessage.ConnectionFailed ||
            messageKind == AddSourceMessage.SaveFailed ||
            messageKind == AddSourceMessage.ActiveDeleteError
    val requiredText = stringResource(Res.string.required)

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = AppIcons.ArrowBack,
                        contentDescription = stringResource(Res.string.navigation_back),
                        modifier = Modifier.size(24.dp),
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = stringResource(
                    if (isEditing) Res.string.settings_servers_actions_edit else Res.string.settings_servers_actions_add,
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (isEditing) {
                IconButton(
                    onClick = { confirmingDelete = true },
                    enabled = canDelete && !busy,
                ) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = stringResource(Res.string.settings_servers_actions_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(if (isEditing) Res.string.edit_server_intro else Res.string.add_server_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isEditing && sourceId != null && !canDelete) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.active_server_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = false
                },
                label = { Text(stringResource(Res.string.settings_servers_fields_name)) },
                singleLine = true,
                isError = nameError,
                supportingText = if (nameError) ({ Text(requiredText) }) else null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    addressError = false
                },
                enabled = !busy,
                label = { Text(stringResource(Res.string.settings_servers_fields_address)) },
                placeholder = { Text(stringResource(Res.string.server_address_placeholder)) },
                singleLine = true,
                isError = addressError,
                supportingText = if (addressError) ({ Text(requiredText) }) else null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(Res.string.settings_servers_fields_username)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(Res.string.settings_servers_fields_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.token_authentication))
                    Text(
                        text = stringResource(Res.string.token_authentication_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = useTokenAuth, onCheckedChange = { useTokenAuth = it })
            }
            if (message != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = message,
                    color = if (messageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
            }
            OutlinedButton(
                onClick = {
                    if (address.isBlank()) {
                        addressError = true
                        return@OutlinedButton
                    }
                    scope.launch {
                        busy = true
                        messageKind = AddSourceMessage.None
                        val result = container.sourceRepository.ping(address, username, password, useTokenAuth)
                        result.fold(
                            onSuccess = { fellBack ->
                                if (fellBack) {
                                    useTokenAuth = false
                                    messageKind = AddSourceMessage.TokenFallback
                                } else {
                                    messageKind = AddSourceMessage.ConnectionOk
                                }
                            },
                            onFailure = { error ->
                                messageKind = AddSourceMessage.ConnectionFailed
                                messageDetail = error.message
                            },
                        )
                        busy = false
                    }
                },
                enabled = !busy,
            ) {
                Text(stringResource(Res.string.settings_servers_actions_test_connection))
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = {
                    nameError = name.isBlank()
                    addressError = address.isBlank()
                    if (nameError || addressError) return@Button
                    scope.launch {
                        busy = true
                        messageKind = AddSourceMessage.None
                        runCatching {
                            val id = sourceId
                            if (id == null) {
                                container.sourceRepository.addServer(name, address, username, password, useTokenAuth)
                            } else {
                                container.sourceRepository.updateServer(id, name, address, username, password, useTokenAuth)
                            }
                        }.fold(
                            onSuccess = {
                                busy = false
                                scope.launch { container.syncManager.sync() }
                                onSaved()
                            },
                            onFailure = { error ->
                                busy = false
                                messageKind = AddSourceMessage.SaveFailed
                                messageDetail = error.message
                            },
                        )
                    }
                },
                enabled = !busy,
            ) {
                Text(stringResource(Res.string.settings_servers_actions_save))
            }
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(Res.string.delete_server_title)) },
            text = { Text(stringResource(Res.string.delete_server_body, name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        val id = sourceId
                        if (id != null) {
                            scope.launch {
                                busy = true
                                val deleted = container.sourceRepository.deleteSource(id)
                                busy = false
                                if (deleted) {
                                    onSaved()
                                } else {
                                    messageKind = AddSourceMessage.ActiveDeleteError
                                }
                            }
                        }
                    },
                ) { Text(stringResource(Res.string.actions_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(Res.string.actions_cancel))
                }
            },
        )
    }
}
