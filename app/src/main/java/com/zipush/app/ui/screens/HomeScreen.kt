package com.zipush.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import com.zipush.app.ui.HeatGrid
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.shortDate
import com.zipush.app.data.github.Repo
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.staggeredEntrance
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.LocalBottomBarSpace
import com.zipush.app.ui.Routes
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SectionTitle
import com.zipush.app.ui.openTab
import com.zipush.app.ui.Tag
import com.zipush.app.ui.theme.StatusColors
import com.zipush.app.ui.WarningBox

@Composable
fun HomeScreen(c: AppContainer, nav: NavHostController) {
    val user by c.session.user.collectAsState()
    val repos by c.session.repos.collectAsState()
    val loading by c.session.loadingRepos.collectAsState()
    val error by c.session.reposError.collectAsState()
    val tokenInfo by c.session.tokenInfo.collectAsState()
    val lastRepo = c.settings.lastRepo.orEmpty()
    var showPublic by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val byVisibility = androidx.compose.runtime.remember(repos, showPublic) { repos.filter { it.isPrivate != showPublic }.take(6) }

    ScreenScaffold(
        title = stringResource(R.string.app_name),
        actions = {
            com.zipush.app.ui.RefreshButton(loading) { c.refreshAll() }
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Greeting(user?.displayName.orEmpty(), Modifier.staggeredEntrance(0)) { com.zipush.app.ui.AccountSwitcher(c, user?.avatarUrl) } }
            item { WeekHero(repos, Modifier.staggeredEntrance(1)) { nav.openTab(Routes.REPOS) } }
            item {
                Row(Modifier.staggeredEntrance(2).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BentoTile(
                        Icons.Default.CloudUpload, stringResource(R.string.home_uploads), stringResource(R.string.home_tile_upload_sub),
                        Modifier.weight(1f).fillMaxHeight(), big = true
                    ) { nav.openTab(Routes.upload()) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BentoTile(Icons.Default.Download, stringResource(R.string.clone_title), stringResource(R.string.home_tile_clone_sub), Modifier.fillMaxWidth()) { nav.openTab(Routes.clone()) }
                        BentoTile(Icons.Default.Bolt, stringResource(R.string.home_actions), stringResource(R.string.home_tile_actions_sub), Modifier.fillMaxWidth()) { nav.navigate(Routes.actions(lastRepo)) }
                    }
                }
            }
            item {
                Row(Modifier.staggeredEntrance(3), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BentoTile(Icons.Default.NewReleases, stringResource(R.string.home_releases), stringResource(R.string.home_tile_releases_sub), Modifier.weight(1f)) { nav.navigate(Routes.releases(lastRepo)) }
                    BentoTile(Icons.Default.Favorite, stringResource(R.string.about_title), stringResource(R.string.home_tile_support_sub), Modifier.weight(1f)) { nav.navigate(Routes.ABOUT) }
                }
            }
            val exp = tokenInfo?.expiresAt

            val soon = exp != null && runCatching { java.time.LocalDate.parse(exp.take(10)).minusDays(7) <= java.time.LocalDate.now() }.getOrDefault(true)
            if (!exp.isNullOrBlank() && soon) {
                item { WarningBox(stringResource(R.string.home_token_expires, exp)) }
            }
            error?.let { e -> item { ErrorBox(e, onRetry = { c.session.refreshReposAsync() }) } }
            if (repos.isEmpty() && !loading && error == null) {
                item { Text(stringResource(R.string.home_no_repos), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (repos.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.home_repos), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { nav.openTab(Routes.REPOS) }) { Text(stringResource(R.string.home_see_all)) }
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 4.dp)) {
                        itemsIndexed(repos.take(6), key = { _, it -> it.id }) { i, r ->
                            HeatRepoCard(c, r, i) { nav.navigate(Routes.repo(r.owner, r.name)) }
                        }
                    }
                }
            }
            if (repos.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(stringResource(if (showPublic) R.string.home_public else R.string.home_private), Modifier.weight(1f))
                        VisibilityButton(showPublic) { showPublic = !showPublic }
                    }
                }
                if (byVisibility.isEmpty()) item {
                    Text(
                        stringResource(if (showPublic) R.string.home_public_none else R.string.home_private_none),
                        Modifier.padding(start = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                itemsIndexed(byVisibility, key = { _, it -> it.id }) { i, r -> RepoCard(r, Modifier.staggeredEntrance(i + 3)) { nav.navigate(Routes.repo(r.owner, r.name)) } }
            }
        }
    }
}

@Composable
private fun VisibilityButton(showPublic: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(if (showPublic) Icons.Default.Lock else Icons.Default.Public, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(if (showPublic) R.string.home_show_private else R.string.home_show_public), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun greetingRes(): Int {
    val h = java.time.LocalTime.now().hour
    return when { h < 12 -> R.string.home_greet_morning; h < 19 -> R.string.home_greet_afternoon; else -> R.string.home_greet_evening }
}

@Composable
private fun Greeting(name: String, modifier: Modifier, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(greetingRes()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name, style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.home_tagline), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

private fun updatedThisWeek(repos: List<Repo>): Int {
    val limit = java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS)
    return repos.count { r -> runCatching { java.time.Instant.parse(r.updatedAt).isAfter(limit) }.getOrDefault(false) }
}

@Composable
private fun WeekHero(repos: List<Repo>, modifier: Modifier, onClick: () -> Unit) {
    val total = repos.size
    val active = updatedThisWeek(repos)
    val target = if (total == 0) 0f else active / total.toFloat()
    val progress by animateFloatAsState(target, tween(700, easing = FastOutSlowInEasing), label = "weekProgress")
    val bg = MaterialTheme.colorScheme.primary
    val fg = MaterialTheme.colorScheme.onPrimary
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(bg).clickable(onClick = onClick).padding(20.dp)) {
        Column {
            Text(stringResource(R.string.home_week_title), style = MaterialTheme.typography.labelLarge, color = fg)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$active", style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, lineHeight = 52.sp), color = fg)
                Text(" / $total", style = MaterialTheme.typography.titleLarge, color = fg, modifier = Modifier.padding(bottom = 7.dp))
                Text(" " + stringResource(R.string.home_repos).lowercase(), style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.padding(bottom = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(fg))
            }
        }
    }
}

@Composable
private fun HeatRepoCard(c: AppContainer, r: Repo, index: Int, onClick: () -> Unit) {
    val counts = com.zipush.app.ui.rememberHeat(c, r.owner, r.name, r.pushedAt)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.width(272.dp).staggeredEntrance(index + 3).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (r.isPrivate) Icons.Default.Lock else Icons.Default.Public, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            r.description?.takeIf { it.isNotBlank() } ?: r.fullName, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        if (counts != null) {
            HeatGrid(counts, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceContainerHighest, weeks = 22, height = 78.dp)
        } else {
            Box(Modifier.fillMaxWidth().height(78.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.activity_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            r.language?.let { Tag(it, MaterialTheme.colorScheme.onSurface) }
            Box(Modifier.weight(1f))
            Text(shortDate(r.updatedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BentoTile(icon: ImageVector, title: String, subtitle: String, modifier: Modifier, big: Boolean = false, onClick: () -> Unit) {
    val bg = if (big) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (big) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(26.dp)
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 700f), label = "bento")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape)
            .background(bg)
            .then(if (big) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = if (big) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(if (big) 30.dp else 22.dp))
        Column {
            Text(title, style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (big) fg else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RepoCard(r: Repo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (r.isPrivate) Icons.Default.Lock else Icons.Default.Public, null,
                Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Tag(stringResource(if (r.isPrivate) R.string.visibility_private else R.string.visibility_public),
                if (r.isPrivate) StatusColors.warn else StatusColors.info)
        }
        if (r.owner.isNotEmpty() && r.fullName.isNotEmpty()) {
            Text(r.fullName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!r.description.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(r.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            r.language?.let { Tag(it, StatusColors.info) }
            if (r.archived) Tag(stringResource(R.string.repo_archived), StatusColors.neutral)
            Box(Modifier.weight(1f))
            Text(shortDate(r.updatedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
