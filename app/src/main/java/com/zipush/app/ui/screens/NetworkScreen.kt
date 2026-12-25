package com.zipush.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.R
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.Tag
import com.zipush.app.ui.staggeredEntrance
import com.zipush.app.ui.theme.StatusColors

private data class Host(val host: String, val what: Int, val token: Boolean)

@Composable
fun NetworkScreen(nav: NavHostController) {
    val hosts = listOf(
        Host("api.github.com", R.string.net_api, true),
        Host("uploads.github.com", R.string.net_uploads, true),
        Host("github.com", R.string.net_git, true),
        Host("codeload.github.com", R.string.net_codeload, false),
        Host("*.githubusercontent.com", R.string.net_content, false),
        Host("*.blob.core.windows.net", R.string.net_blob, false),
        Host("avatars.githubusercontent.com", R.string.net_avatars, false)
    )
    ScreenScaffold(title = stringResource(R.string.net_title), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.net_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
            hosts.forEachIndexed { i, h ->
                AppCard(Modifier.staggeredEntrance(i)) {
                    Text(h.host, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(h.what), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    if (h.token) Tag(stringResource(R.string.net_token_sent), StatusColors.warn) else Tag(stringResource(R.string.net_token_never), StatusColors.ok)
                }
            }
            Text(stringResource(R.string.net_footer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }
}
