package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.AppCheckTokenCheckResult
import com.example.core.AppCheckTokenState
import com.example.core.AutoApiDiscoveryEngine
import com.example.core.SecureTokenVault
import com.example.core.TokenVaultSlot
import com.example.core.UniversalConnectorCatalog
import com.example.core.getAppCheckDiagnostics
import com.example.core.probeAppCheckToken
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun TokenManagerScreen(
    onOpenSettings: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vault = remember(context) { SecureTokenVault(context) }
    val appCheckDiag = remember(context) { getAppCheckDiagnostics(context) }

    var statuses by remember { mutableStateOf(vault.getAllStatuses()) }
    var editingSlot by remember { mutableStateOf<TokenVaultSlot?>(null) }
    var pendingOverwrite by remember { mutableStateOf<Pair<TokenVaultSlot, String>?>(null) }
    var appCheckResult by remember { mutableStateOf<AppCheckTokenCheckResult?>(null) }
    var checkingAppCheck by remember { mutableStateOf(false) }

    fun refreshStatuses() {
        statuses = vault.getAllStatuses()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Token Manager",
                subtitle = "Android Keystore AES-256-GCM vault • Update without rebuilding APK"
            )
        }
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BrandBlueDim.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Secrets stay encrypted only on this device (excluded from cloud backup, Firestore, logs, and AI chats). Overwriting an existing token always asks for confirmation and saves a rollback backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            copyToClipboard(context, "AI Workforce Redacted Config", vault.exportRedactedConfigSummary())
                            onNotify("Redacted config template copied (zero secrets included).")
                        }) {
                            Text("Copy Config Summary")
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("App Check & SHA")
                        }
                    }
                }
            }
        }
        item {
            WorkforceCard(borderColor = BrandBlue.copy(alpha = 0.45f)) {
                Text("Firebase App Check (${appCheckDiag.buildType})", style = MaterialTheme.typography.titleSmall, color = BrandBlueBright)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Provider: ${appCheckDiag.providerName}\nAuto-generated & refreshed by Firebase SDK — never stored as a permanent secret.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        enabled = !checkingAppCheck,
                        onClick = {
                            checkingAppCheck = true
                            scope.launch {
                                appCheckResult = probeAppCheckToken(forceRefresh = true)
                                checkingAppCheck = false
                            }
                        },
                        modifier = Modifier.testTag("token_manager_check_app_check")
                    ) {
                        Text(if (checkingAppCheck) "Refreshing..." else "Validate App Check")
                    }
                }
                appCheckResult?.let { res ->
                    Spacer(Modifier.height(6.dp))
                    val c = when (res.state) {
                        AppCheckTokenState.VALID -> StatusSuccess
                        AppCheckTokenState.EXPIRED -> StatusWarning
                        else -> StatusError
                    }
                    Text("${res.state.name}: ${res.message}", style = MaterialTheme.typography.labelSmall, color = c)
                    if (!res.remediation.isNullOrBlank()) {
                        Text(res.remediation, style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                    }
                }
            }
        }
        items(statuses, key = { it.slot.id }) { status ->
            val pillColor = if (status.isConfigured) StatusSuccess else TextMuted
            WorkforceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(status.slot.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(status.slot.category.label, style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(if (status.isConfigured) "CONFIGURED" else "EMPTY", pillColor)
                }
                Spacer(Modifier.height(4.dp))
                Text(status.slot.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text("Value: ${status.maskedValue}", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                if (status.slot.editable) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { editingSlot = status.slot },
                            modifier = Modifier.testTag("edit_token_${status.slot.id}")
                        ) {
                            Text(if (status.isConfigured) "Replace" else "Add Token")
                        }
                        if (status.slot.id == "github_pat" && status.isConfigured) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val gh = UniversalConnectorCatalog.findById("github") ?: return@launch
                                    val res = AutoApiDiscoveryEngine.verifyConnection(gh, vault)
                                    onNotify("GitHub: ${res.message}")
                                }
                            }) {
                                Text("Test")
                            }
                        }
                        if (status.hasBackup) {
                            TextButton(onClick = {
                                vault.rollbackToken(status.slot.id)
                                    .onSuccess {
                                        refreshStatuses()
                                        onNotify("Restored previous backup for ${status.slot.label}.")
                                    }
                                    .onFailure { onNotify(it.localizedMessage ?: "Rollback failed.") }
                            }) {
                                Text("Rollback")
                            }
                        }
                        if (status.isConfigured) {
                            TextButton(onClick = {
                                vault.deleteToken(status.slot.id)
                                    .onSuccess {
                                        refreshStatuses()
                                        onNotify("Cleared ${status.slot.label} (backup retained).")
                                    }
                            }) {
                                Text("Clear", color = StatusError)
                            }
                        }
                    }
                }
            }
        }
    }

    editingSlot?.let { slot ->
        var input by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingSlot = null },
            title = { Text("Update ${slot.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            error = null
                        },
                        label = { Text("Authorized Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("token_secure_input")
                    )
                    if (slot.helperHint.isNotBlank()) {
                        Text(slot.helperHint, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    if (!error.isNullOrBlank()) {
                        Text(error!!, style = MaterialTheme.typography.labelSmall, color = StatusError)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val vErr = vault.validateFormat(slot.id, input)
                    if (vErr != null) {
                        error = vErr
                    } else if (vault.hasToken(slot.id)) {
                        pendingOverwrite = slot to input
                        editingSlot = null
                    } else {
                        vault.saveToken(slot.id, input)
                            .onSuccess {
                                refreshStatuses()
                                onNotify("Saved securely for ${slot.label} (active immediately).")
                                editingSlot = null
                            }
                            .onFailure { error = it.localizedMessage ?: "Save failed." }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSlot = null }) { Text("Cancel") } }
        )
    }

    pendingOverwrite?.let { (slot, newValue) ->
        AlertDialog(
            onDismissRequest = { pendingOverwrite = null },
            title = { Text("Confirm Token Replacement") },
            text = {
                Text("Replace the existing token for '${slot.label}'? The previous encrypted value will be saved to your rollback backup.")
            },
            confirmButton = {
                Button(onClick = {
                    vault.saveToken(slot.id, newValue)
                        .onSuccess {
                            refreshStatuses()
                            onNotify("Replaced token for ${slot.label} (backup saved).")
                        }
                        .onFailure { onNotify(it.localizedMessage ?: "Replacement failed.") }
                    pendingOverwrite = null
                }) { Text("Confirm Replace") }
            },
            dismissButton = { TextButton(onClick = { pendingOverwrite = null }) { Text("Cancel") } }
        )
    }
}
