package com.zipush.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import com.zipush.app.AppContainer
import com.zipush.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AddAccountDialog(c: AppContainer, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.acct_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    token, { token = it.trim() }, singleLine = true, label = { Text(stringResource(R.string.login_token_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrect = false)
                )
                Text(stringResource(R.string.acct_add_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                com.zipush.app.ui.screens.TokenLinks()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(enabled = token.isNotBlank() && !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    try { c.upload.reset(); c.session.connect(token); onDismiss() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = describeError(context, e) }
                    finally { busy = false }
                }
            }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun rememberActiveAccount(c: AppContainer): com.zipush.app.data.secure.TokenStore.Account? {
    val accounts by c.session.accounts.collectAsState()
    val active by c.session.activeId.collectAsState()
    return accounts.firstOrNull { it.id == active }
}

@Composable
fun AccountSwitcher(c: AppContainer, avatarUrl: String?, modifier: Modifier = Modifier) {
    val accounts by c.session.accounts.collectAsState()
    val active by c.session.activeId.collectAsState()
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(modifier) {
        val me = accounts.firstOrNull { it.id == active }
        Avatar(
            avatarUrl ?: me?.avatarUrl, me?.name?.ifBlank { me.login }.orEmpty(), 48.dp,
            Modifier.clip(CircleShape).clickable { open = true }, contentDescription = stringResource(R.string.acct_switch), login = me?.login
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            accounts.forEach { a ->
                DropdownMenuItem(
                    text = { Column { Text(a.name.ifBlank { a.login }); Text("@" + a.login, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                    leadingIcon = {
                        Avatar(a.avatarUrl, a.name.ifBlank { a.login }, 28.dp, login = a.login)
                    },
                    trailingIcon = { if (a.id == active) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { open = false; if (a.id != active) { c.upload.reset(); c.session.switchTo(a.id) } }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.acct_add)) },
                leadingIcon = { Icon(Icons.Default.Add, null) },
                onClick = { open = false; adding = true }
            )
        }
    }
    if (adding) AddAccountDialog(c) { adding = false }
}

@Composable
fun AccountsSection(c: AppContainer, modifier: Modifier = Modifier) {
    val accounts by c.session.accounts.collectAsState()
    val active by c.session.activeId.collectAsState()
    val info by c.session.tokenInfo.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<com.zipush.app.data.secure.TokenStore.Account?>(null) }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    val border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.acct_label).uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )
        accounts.forEach { a ->
            val isActive = a.id == active
            androidx.compose.material3.Surface(
                shape = shape, border = border, color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = if (isActive) 3.dp else 0.dp,
                modifier = Modifier.fillMaxWidth().clip(shape).clickable(enabled = !isActive) { c.upload.reset(); c.session.switchTo(a.id) }
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(a.avatarUrl, a.name.ifBlank { a.login }, 52.dp, login = a.login)
                    Column(Modifier.weight(1f)) {
                        Text(a.name.ifBlank { a.login }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("@${a.login} • " + stringResource(R.string.acct_token), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (isActive) {
                            Text(
                                stringResource(R.string.acct_active).uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                modifier = Modifier.padding(top = 6.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    TextButton(onClick = { removing = a }) { Text(stringResource(R.string.acct_sign_out), color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        androidx.compose.material3.Surface(
            shape = shape, border = border, color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().clip(shape).clickable { adding = true }
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.acct_new), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                androidx.compose.foundation.layout.Spacer(Modifier.size(24.dp))
            }
        }
    }
    if (adding) AddAccountDialog(c) { adding = false }
    removing?.let { acc ->
        ConfirmDialog(
            title = stringResource(R.string.acct_remove),
            text = stringResource(R.string.acct_remove_body, acc.login),
            confirmLabel = stringResource(R.string.acct_sign_out), destructive = true,
            onDismiss = { removing = null },
            onConfirm = { removing = null; c.upload.reset(); c.session.removeAccount(acc.id) }
        )
    }
}
