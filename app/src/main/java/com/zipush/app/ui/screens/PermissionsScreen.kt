package com.zipush.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.data.TokenKind
import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.GitHubException
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.Dropdown
import com.zipush.app.ui.Load
import com.zipush.app.ui.LoadingBox
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SectionTitle
import com.zipush.app.ui.Tag
import com.zipush.app.ui.rememberLoader
import com.zipush.app.ui.theme.StatusColors

private enum class PermState { Granted, Denied, Unknown }
private data class Probe(val labelRes: Int, val state: PermState, val detail: String?)

private suspend fun probe(labelRes: Int, block: suspend () -> Unit): Probe = try {
    block()
    Probe(labelRes, PermState.Granted, null)
} catch (e: GitHubException) {
    when (e.kind) {
        ErrorKind.Forbidden, ErrorKind.Unauthorized -> Probe(labelRes, PermState.Denied, e.acceptedPermissions ?: e.message)

        else -> Probe(labelRes, PermState.Unknown, e.message)
    }
}

@Composable
fun PermissionsScreen(c: AppContainer, nav: NavHostController) {
    val repos by c.session.repos.collectAsState()
    val info by c.session.tokenInfo.collectAsState()
    var repoFull by rememberSaveable { mutableStateOf(c.settings.lastRepo.orEmpty()) }
    val repo = repos.firstOrNull { it.fullName == repoFull }

    val probes = rememberLoader(repoFull, repos.size) {
        if (repo == null) emptyList() else listOf(
            probe(R.string.perm_metadata) { c.api.getRepo(repo.owner, repo.name) },
            probe(R.string.perm_contents_read) { c.api.listContents(repo.owner, repo.name, "", repo.defaultBranch) },
            probe(R.string.perm_actions_read) { c.api.workflows(repo.owner, repo.name) },
            probe(R.string.perm_releases_read) { c.api.releases(repo.owner, repo.name) }
        )
    }

    ScreenScaffold(title = stringResource(R.string.settings_permissions), onBack = { nav.popBackStack() }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.perm_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AppCard {
                Text(
                    stringResource(
                        when (info?.kind) {
                            TokenKind.FineGrained -> R.string.token_fine_grained
                            TokenKind.Classic -> R.string.token_classic
                            else -> R.string.token_unknown
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                info?.expiresAt?.let { Text(stringResource(R.string.token_expires, it), style = MaterialTheme.typography.bodySmall) }
                val scopes = info?.classicScopes
                if (scopes != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.perm_classic_scopes, if (scopes.isEmpty()) "—" else scopes.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
                } else if (info?.kind == TokenKind.FineGrained) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.perm_fine_grained_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionTitle(stringResource(R.string.perm_repo_checks))
            Dropdown(
                label = repoFull.ifBlank { stringResource(R.string.upload_choose_repo) },
                options = repos, optionLabel = { it.fullName }, onSelect = { repoFull = it.fullName }
            )
            if (repo != null) {
                when (val st = probes.state) {
                    is Load.Loading -> LoadingBox()
                    is Load.Fail -> {}
                    is Load.Ok -> st.value.forEach { p ->
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(p.labelRes), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                when (p.state) {
                                    PermState.Granted -> Tag(stringResource(R.string.perm_granted), StatusColors.ok)
                                    PermState.Denied -> Tag(stringResource(R.string.perm_denied), StatusColors.bad)
                                    PermState.Unknown -> Tag(stringResource(R.string.perm_unknown), StatusColors.warn)
                                }
                            }
                            if (p.state != PermState.Granted && !p.detail.isNullOrBlank()) {
                                Text(p.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Button(onClick = { probes.reload() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.perm_recheck)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
