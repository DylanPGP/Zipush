package com.zipush.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.shortDate
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.EmptyState
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.Load
import com.zipush.app.ui.LoadingBox
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.Tag
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.rememberLoader
import com.zipush.app.ui.staggeredEntrance
import com.zipush.app.ui.theme.StatusColors

@Composable
fun CommitsScreen(c: AppContainer, nav: NavHostController, owner: String, name: String, branch: String) {
    val context = LocalContext.current
    val loader = rememberLoader(owner, name, branch) { c.api.commits(owner, name, branch.ifBlank { c.api.getRepo(owner, name).defaultBranch }) }
    ScreenScaffold(title = stringResource(R.string.commits_title), onBack = { nav.popBackStack() }) { pad ->
        when (val st = loader.state) {
            is Load.Loading -> LoadingBox(Modifier.padding(pad))
            is Load.Fail -> ErrorBox(st.error, onRetry = { loader.reload() }, modifier = Modifier.padding(pad).padding(16.dp))
            is Load.Ok -> if (st.value.isEmpty()) EmptyState(Icons.Default.History, stringResource(R.string.commits_none), Modifier.padding(pad)) else LazyColumn(
                Modifier.padding(pad),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(st.value, key = { _, it -> it.sha }) { i, cm ->
                    AppCard(Modifier.staggeredEntrance(i), onClick = { openUrl(context, cm.htmlUrl) }) {
                        Text(cm.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Tag(cm.sha.take(7), StatusColors.info)
                            Text(cm.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Text(shortDate(cm.date), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
