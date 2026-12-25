package com.zipush.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.data.github.ProfileUpdate
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.WarningBox
import com.zipush.app.ui.describeError
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.staggeredEntrance
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(c: AppContainer, nav: NavHostController) {
    val user by c.session.user.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val u = user

    var name by remember(u?.login) { mutableStateOf(u?.name.orEmpty()) }
    var bio by remember(u?.login) { mutableStateOf(u?.bio.orEmpty()) }
    var company by remember(u?.login) { mutableStateOf(u?.company.orEmpty()) }
    var location by remember(u?.login) { mutableStateOf(u?.location.orEmpty()) }
    var blog by remember(u?.login) { mutableStateOf(u?.blog.orEmpty()) }
    var twitter by remember(u?.login) { mutableStateOf(u?.twitter.orEmpty()) }
    var email by remember(u?.login) { mutableStateOf(u?.publicEmail.orEmpty()) }
    var hireable by remember(u?.login) { mutableStateOf(u?.hireable == true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ScreenScaffold(title = stringResource(R.string.profile_title), onBack = { nav.popBackStack() }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.fillMaxWidth().staggeredEntrance(0), horizontalAlignment = Alignment.CenterHorizontally) {
                val saved = com.zipush.app.ui.rememberActiveAccount(c)
                val shownName = u?.displayName ?: saved?.name?.ifBlank { saved.login }.orEmpty()
                com.zipush.app.ui.Avatar(
                    u?.avatarUrl ?: saved?.avatarUrl, shownName, 116.dp,
                    Modifier.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape), login = u?.login ?: saved?.login
                )
                Spacer(Modifier.height(14.dp))
                Text(shownName, style = MaterialTheme.typography.headlineMedium)
                Text("@" + (u?.login ?: saved?.login.orEmpty()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.profile_counts, u?.followers ?: 0, u?.following ?: 0, u?.publicRepos ?: 0),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppCard(Modifier.staggeredEntrance(2)) {
                Text(stringResource(R.string.profile_photo_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.profile_photo_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { openUrl(context, "https://github.com/settings/profile") }) { Text(stringResource(R.string.profile_photo_open)) }
            }

            AppCard(Modifier.staggeredEntrance(3)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(name, { name = it }, R.string.profile_name)
                    Field(bio, { bio = it }, R.string.profile_bio, singleLine = false)
                    Field(company, { company = it }, R.string.profile_company)
                    Field(location, { location = it }, R.string.profile_location)
                    Field(blog, { blog = it }, R.string.profile_blog)
                    Field(twitter, { twitter = it.removePrefix("@") }, R.string.profile_twitter)
                    Field(email, { email = it.trim() }, R.string.profile_email)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.profile_hireable), Modifier.weight(1f))
                        Switch(hireable, { hireable = it })
                    }
                }
            }
            WarningBox(stringResource(R.string.profile_perm_note))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            Button(
                enabled = !busy && u != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        try {
                            val updated = c.api.updateProfile(ProfileUpdate(name.trim(), bio.trim(), company.trim(), location.trim(), blog.trim(), twitter.trim(), email.trim(), hireable))
                            c.session.setUser(updated)
                            Toast.makeText(context, R.string.profile_saved, Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            error = describeError(context, e)
                        } finally { busy = false }
                    }
                }
            ) { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.profile_save)) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: Int, singleLine: Boolean = true) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = singleLine, label = { Text(stringResource(label)) }, minLines = if (singleLine) 1 else 2)
}
