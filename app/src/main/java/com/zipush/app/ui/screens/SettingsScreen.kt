package com.zipush.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.data.prefs.Appearance
import com.zipush.app.data.prefs.NotifyRuns
import com.zipush.app.data.prefs.ThemeMode
import com.zipush.app.ui.AccountsSection
import com.zipush.app.ui.LocalBottomBarSpace
import com.zipush.app.ui.Routes
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SectionTitle
import com.zipush.app.ui.describeError
import kotlinx.coroutines.launch
import java.util.Locale

private val LANGUAGES = listOf("en" to "English", "es" to "Español", "pt" to "Português", "ru" to "Русский")

@Composable
fun SettingsScreen(c: AppContainer, nav: NavHostController) {
    val context = LocalContext.current
    val user by c.session.user.collectAsState()
    val appearance by c.settings.appearance.collectAsState()
    var reportPick by remember { mutableStateOf<Int?>(null) }
    var pickLanguage by remember { mutableStateOf(false) }

    val currentLang = AppCompatDelegate.getApplicationLocales().toLanguageTags().ifEmpty { Locale.getDefault().language }.take(2)
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    ScreenScaffold(title = stringResource(R.string.nav_settings)) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val saved = com.zipush.app.ui.rememberActiveAccount(c)
                val shownName = user?.displayName ?: saved?.name?.ifBlank { saved.login }.orEmpty()
                com.zipush.app.ui.Avatar(
                    user?.avatarUrl ?: saved?.avatarUrl, shownName, 104.dp,
                    Modifier.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape), login = user?.login ?: saved?.login
                )
                Spacer(Modifier.height(12.dp))
                Text(shownName, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@" + (user?.login ?: saved?.login.orEmpty()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AccountsSection(c)

            SectionTitle(stringResource(R.string.settings_appearance))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(ThemeMode.System, ThemeMode.Light, ThemeMode.Dark).forEach { m ->
                    ThemeTile(
                        mode = m, selected = appearance.mode == m, modifier = Modifier.weight(1f),
                        label = stringResource(when (m) {
                            ThemeMode.System -> R.string.appearance_system
                            ThemeMode.Light -> R.string.appearance_light
                            ThemeMode.Dark -> R.string.appearance_dark
                        })
                    ) { c.settings.saveAppearance(Appearance(m)) }
                }
            }

            SectionTitle(stringResource(R.string.report_section))
            SettingsGroup {
                SettingsRow(Icons.Default.ContentCopy, stringResource(R.string.report_copy_repo), null) { reportPick = 0 }
                SettingsRow(Icons.Default.BugReport, stringResource(R.string.report_copy_last_failure), null, last = true) { reportPick = 1 }
            }

            NotifySection(c)

            SectionTitle(stringResource(R.string.settings_app_permissions))
            SettingsGroup {
                SettingsRow(Icons.Default.Person, stringResource(R.string.settings_profile), null) { nav.navigate(Routes.PROFILE) }
                SettingsRow(Icons.Default.Key, stringResource(R.string.settings_permissions), null) { nav.navigate(Routes.PERMISSIONS) }
                SettingsRow(Icons.Default.Badge, stringResource(R.string.settings_identity), null) { nav.navigate(Routes.IDENTITY) }
                SettingsRow(Icons.Default.Shield, stringResource(R.string.net_title), null, last = true) { nav.navigate(Routes.NETWORK) }
            }

            SectionTitle(stringResource(R.string.settings_language))
            SettingsGroup {
                SettingsRow(Icons.Default.Language, stringResource(R.string.settings_language), LANGUAGES.firstOrNull { it.first == currentLang }?.second ?: "English", last = true) { pickLanguage = true }
            }

            SectionTitle(stringResource(R.string.settings_about))
            SettingsGroup {
                SettingsRow(Icons.Default.Favorite, stringResource(R.string.about_title), null, last = true) { nav.navigate(Routes.ABOUT) }
            }
            Text(
                stringResource(R.string.settings_version, version),
                Modifier.fillMaxWidth().padding(bottom = 24.dp + LocalBottomBarSpace.current), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    reportPick?.let { mode -> ReportRepoPicker(c, failure = mode == 1) { reportPick = null } }
    if (pickLanguage) {
        AlertDialog(
            onDismissRequest = { pickLanguage = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    LANGUAGES.forEach { (tag, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)); pickLanguage = false
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = currentLang == tag, onClick = null, modifier = Modifier.padding(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickLanguage = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun NotifySection(c: AppContainer) {
    val context = LocalContext.current
    val want by c.settings.notifyRuns.collectAsState()
    var pending by remember { mutableStateOf<NotifyRuns?>(null) }
    fun save(n: NotifyRuns) { c.settings.saveNotifyRuns(n); c.notifier.sync(); if (n.success || n.failure) c.notifier.checkSoon(5) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.let { if (granted) save(it) else Toast.makeText(context, R.string.notify_blocked, Toast.LENGTH_LONG).show() }
        pending = null
    }
    fun change(n: NotifyRuns) {
        val turningOn = (n.success && !want.success) || (n.failure && !want.failure)
        when {
            !turningOn || c.notifier.canNotify() -> save(n)
            Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> {
                pending = n; ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> Toast.makeText(context, R.string.notify_blocked, Toast.LENGTH_LONG).show()
        }
    }
    SectionTitle(stringResource(R.string.notify_section))
    SettingsGroup {
        SwitchRow(Icons.Default.CheckCircle, stringResource(R.string.notify_on_success), want.success) { change(want.copy(success = it)) }
        HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow(Icons.Default.Error, stringResource(R.string.notify_on_failure), want.failure) { change(want.copy(failure = it)) }
    }
    Text(
        stringResource(R.string.notify_note), Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
        content = content
    )
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, value: String?, last: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!last) HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ThemeTile(mode: ThemeMode, selected: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(110.dp).clip(shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, shape)
        ) {
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                if (mode != ThemeMode.Dark) PhoneHalf(Color.White, Color.Black, Modifier.weight(1f))
                if (mode != ThemeMode.Light) PhoneHalf(Color.Black, Color.White, Modifier.weight(1f))
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(8.dp).size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(16.dp)) }
            }
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PhoneHalf(bg: Color, fg: Color, modifier: Modifier) {
    Box(modifier.fillMaxHeight().background(bg).padding(horizontal = 10.dp, vertical = 12.dp)) {
        Box(Modifier.align(Alignment.TopCenter).width(26.dp).height(7.dp).clip(CircleShape).background(fg))
        Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(34.dp).height(6.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f)))
            Box(Modifier.width(22.dp).height(6.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f)))
        }
    }
}

@Composable
private fun ReportRepoPicker(c: AppContainer, failure: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repos by c.session.repos.collectAsState()
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (failure) R.string.report_copy_last_failure else R.string.report_copy_repo)) },
        text = {
            if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Text(stringResource(R.string.report_working))
            } else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(repos.size) { i ->
                    val r = repos[i]
                    Text(
                        r.fullName, Modifier.fillMaxWidth().clickable {
                            busy = true
                            scope.launch {
                                try {
                                    if (failure) {
                                        val run = c.reports.latestFailedRun(r.owner, r.name)
                                        if (run == null) Toast.makeText(context, R.string.report_no_failure, Toast.LENGTH_LONG).show()
                                        else { com.zipush.app.ui.copyText(context, c.reports.failureReport(r.owner, r.name, run)); Toast.makeText(context, R.string.report_copied, Toast.LENGTH_SHORT).show() }
                                    } else {
                                        com.zipush.app.ui.copyText(context, c.reports.repoReport(r.owner, r.name)); Toast.makeText(context, R.string.report_copied, Toast.LENGTH_SHORT).show()
                                    }
                                    onDismiss()
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { Toast.makeText(context, describeError(context, e), Toast.LENGTH_LONG).show(); busy = false }
                            }
                        }.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } }
    )
}
