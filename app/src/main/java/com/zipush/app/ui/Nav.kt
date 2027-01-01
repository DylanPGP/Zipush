package com.zipush.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Download
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.data.AuthState
import com.zipush.app.ui.screens.CloneScreen
import com.zipush.app.ui.screens.AboutScreen
import com.zipush.app.ui.screens.ActionsScreen
import com.zipush.app.ui.screens.FileEditorScreen
import com.zipush.app.ui.screens.HomeScreen
import com.zipush.app.ui.screens.IdentityScreen
import com.zipush.app.ui.screens.LoginScreen
import com.zipush.app.ui.screens.CommitsScreen
import com.zipush.app.ui.screens.NetworkScreen
import com.zipush.app.ui.screens.PermissionsScreen
import com.zipush.app.ui.screens.ProfileScreen
import com.zipush.app.ui.screens.ReleasesScreen
import com.zipush.app.ui.screens.ReposScreen
import com.zipush.app.ui.screens.RepoScreen
import com.zipush.app.ui.screens.RunScreen
import com.zipush.app.ui.screens.SettingsScreen
import com.zipush.app.ui.screens.UploadScreen
import com.zipush.app.ui.theme.ZipushTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun enc(s: String): String = Uri.encode(s)

object Routes {
    const val HOME = "home"
    const val REPOS = "repos"
    const val SETTINGS = "settings"
    const val IDENTITY = "identity"
    const val PERMISSIONS = "permissions"
    const val PROFILE = "profile"
    const val CLONE = "clone?link={link}"
    fun clone(link: String = "") = "clone?link=${enc(link)}"
    const val NETWORK = "network"
    const val ABOUT = "about"

    const val COMMITS = "commits/{owner}/{name}?branch={branch}"
    fun commits(owner: String, name: String, branch: String) = "commits/${enc(owner)}/${enc(name)}?branch=${enc(branch)}"

    const val UPLOAD = "upload?repo={repo}&branch={branch}&dir={dir}"
    fun upload(repo: String = "", branch: String = "", dir: String = "") =
        "upload?repo=${enc(repo)}&branch=${enc(branch)}&dir=${enc(dir)}"

    const val REPO = "repo/{owner}/{name}"
    fun repo(owner: String, name: String) = "repo/${enc(owner)}/${enc(name)}"

    const val FILE = "file?owner={owner}&repo={repo}&branch={branch}&path={path}&new={new}&template={template}"
    fun file(owner: String, repo: String, branch: String, path: String, isNew: Boolean = false, template: String = "") =
        "file?owner=${enc(owner)}&repo=${enc(repo)}&branch=${enc(branch)}&path=${enc(path)}&new=$isNew&template=${enc(template)}"

    const val ACTIONS = "actions?repo={repo}"
    fun actions(repo: String = "") = "actions?repo=${enc(repo)}"

    const val RUN = "run/{owner}/{repo}/{id}"
    fun run(owner: String, repo: String, id: Long) = "run/${enc(owner)}/${enc(repo)}/$id"

    const val RELEASES = "releases?repo={repo}"
    fun releases(repo: String = "") = "releases?repo=${enc(repo)}"
}

@Composable
fun ZipushRoot(container: AppContainer) {
    val appearance by container.settings.appearance.collectAsState()
    ZipushTheme(appearance) {
        androidx.compose.material3.Surface(
            Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            val auth by container.session.authState.collectAsState()
            when (auth) {
                AuthState.Checking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                AuthState.SignedOut -> LoginScreen(container)
                AuthState.SignedIn -> MainNav(container)
            }
        }
    }
}

private fun NavBackStackEntry.arg(name: String): String = arguments?.getString(name).orEmpty()

fun NavHostController.openTab(route: String) {
    if (route == Routes.HOME) {
        popBackStack(Routes.HOME, inclusive = false, saveState = true)
    } else navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun rememberNested(nav: NavHostController): Boolean =
    rememberSaveable { nav.previousBackStackEntry?.destination?.route != Routes.HOME }

// Alto que ocupa la barra flotante, 0 en las pantallas que no la muestran.
// Cada pestaña lo suma al final de su scroll para que el último elemento no quede tapado.
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

@Composable
fun MainNav(c: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val top = entry?.destination?.route?.substringBefore('?')

    val parent = remember(entry) { nav.previousBackStackEntry?.destination?.route }
    val showBar = top == "home" || (parent == Routes.HOME && (top == "repos" || top == "upload" || top == "settings" || top == "clone"))

    val openRun by c.openRun.collectAsState()
    LaunchedEffect(openRun) {
        openRun?.let { r -> c.openRun.value = null; nav.navigate(Routes.run(r.owner, r.repo, r.id)) }
    }

    var barHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    // La barra va encima del contenido y no debajo en una Column: así no reserva una franja
    // con el color de fondo y las tarjetas se ven pasar por detrás.
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBottomBarSpace provides if (showBar) barHeight else 0.dp) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                enterTransition = { fadeIn(tween(240, easing = FastOutSlowInEasing)) + slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 12 } },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = { fadeIn(tween(220, easing = FastOutSlowInEasing)) + slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 16 } },
                popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 12 } }
            ) {
                composable(Routes.HOME) { HomeScreen(c, nav) }
                composable(Routes.REPOS) { ReposScreen(c, nav) }
                composable(Routes.SETTINGS) { SettingsScreen(c, nav) }
                composable(Routes.IDENTITY) { IdentityScreen(c, nav) }
                composable(Routes.PERMISSIONS) { PermissionsScreen(c, nav) }
                composable(Routes.PROFILE) { ProfileScreen(c, nav) }
                composable(
                    Routes.CLONE,
                    arguments = listOf(navArgument("link") { type = NavType.StringType; defaultValue = "" })
                ) { e -> CloneScreen(c, nav, e.arg("link"), nested = rememberNested(nav)) }
                composable(Routes.NETWORK) { NetworkScreen(nav) }
                composable(Routes.ABOUT) { AboutScreen(c, nav) }
                composable(
                    Routes.COMMITS,
                    arguments = listOf(
                        navArgument("owner") { type = NavType.StringType },
                        navArgument("name") { type = NavType.StringType },
                        navArgument("branch") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { e -> CommitsScreen(c, nav, e.arg("owner"), e.arg("name"), e.arg("branch")) }

                composable(
                    Routes.UPLOAD,
                    arguments = listOf("repo", "branch", "dir").map {
                        navArgument(it) { type = NavType.StringType; defaultValue = "" }
                    }
                ) { e -> UploadScreen(c, nav, e.arg("repo"), e.arg("branch"), e.arg("dir"), nested = rememberNested(nav)) }

                composable(
                    Routes.REPO,
                    arguments = listOf(navArgument("owner") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType })
                ) { e -> RepoScreen(c, nav, e.arg("owner"), e.arg("name")) }

                composable(
                    Routes.FILE,
                    arguments = listOf(
                        navArgument("owner") { type = NavType.StringType; defaultValue = "" },
                        navArgument("repo") { type = NavType.StringType; defaultValue = "" },
                        navArgument("branch") { type = NavType.StringType; defaultValue = "" },
                        navArgument("path") { type = NavType.StringType; defaultValue = "" },
                        navArgument("new") { type = NavType.BoolType; defaultValue = false },
                        navArgument("template") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { e ->
                    FileEditorScreen(
                        c, nav, e.arg("owner"), e.arg("repo"), e.arg("branch"), e.arg("path"),
                        e.arguments?.getBoolean("new") ?: false, e.arg("template")
                    )
                }

                composable(
                    Routes.ACTIONS,
                    arguments = listOf(navArgument("repo") { type = NavType.StringType; defaultValue = "" })
                ) { e -> ActionsScreen(c, nav, e.arg("repo")) }

                composable(
                    Routes.RUN,
                    arguments = listOf(
                        navArgument("owner") { type = NavType.StringType },
                        navArgument("repo") { type = NavType.StringType },
                        navArgument("id") { type = NavType.LongType }
                    )
                ) { e -> RunScreen(c, nav, e.arg("owner"), e.arg("repo"), e.arguments?.getLong("id") ?: 0L) }

                composable(
                    Routes.RELEASES,
                    arguments = listOf(navArgument("repo") { type = NavType.StringType; defaultValue = "" })
                ) { e -> ReleasesScreen(c, nav, e.arg("repo")) }
            }
        }
        if (showBar) BottomBar(
            nav, top,
            Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = with(density) { it.height.toDp() } }
        )
    }
}

@Composable
private fun BottomBar(nav: NavHostController, current: String?, modifier: Modifier = Modifier) {
    data class Item(val route: String, val base: String, val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)
    val items = listOf(
        Item(Routes.HOME, "home", R.string.nav_home, Icons.Default.Home),
        Item(Routes.REPOS, "repos", R.string.nav_repos, Icons.Default.Folder),
        Item(Routes.clone(), "clone", R.string.nav_clone, Icons.Default.Download),
        Item(Routes.upload(), "upload", R.string.nav_upload, Icons.Default.CloudUpload),
        Item(Routes.SETTINGS, "settings", R.string.nav_settings, Icons.Default.Settings)
    )

    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(32.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(32.dp))
                // Retiene los toques entre iconos; si no, abrirían la tarjeta que haya detrás.
                .pointerInput(Unit) {}
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = current == item.base
                val bg by androidx.compose.animation.animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, label = "pillBg"
                )
                val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    Modifier.clip(RoundedCornerShape(26.dp)).background(bg)
                        .clickable { if (!selected) nav.openTab(item.route) }
                        .padding(horizontal = if (selected) 16.dp else 13.dp, vertical = 11.dp)
                        .animateContentSize(),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(item.icon, contentDescription = stringResource(item.labelRes), tint = fg, modifier = Modifier.size(22.dp))
                    if (selected) Text(stringResource(item.labelRes), color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}
