package com.zipush.app.data

import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.GhUser
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.GitHubException
import com.zipush.app.data.github.Repo
import com.zipush.app.data.secure.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Headers

sealed interface AuthState {
    object Checking : AuthState
    object SignedOut : AuthState
    object SignedIn : AuthState
}

enum class TokenKind { FineGrained, Classic, Unknown }

data class TokenInfo(val kind: TokenKind, val classicScopes: List<String>?, val expiresAt: String?)

class Session(private val api: GitHubApi, private val tokens: TokenStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _tokenRejected = MutableStateFlow(false)
    val tokenRejected: StateFlow<Boolean> = _tokenRejected.asStateFlow()

    private val _auth = MutableStateFlow<AuthState>(AuthState.Checking)
    val authState: StateFlow<AuthState> = _auth.asStateFlow()

    private val _user = MutableStateFlow<GhUser?>(null)
    val user: StateFlow<GhUser?> = _user.asStateFlow()

    private val _tokenInfo = MutableStateFlow<TokenInfo?>(null)
    val tokenInfo: StateFlow<TokenInfo?> = _tokenInfo.asStateFlow()

    private val _repos = MutableStateFlow<List<Repo>>(emptyList())
    val repos: StateFlow<List<Repo>> = _repos.asStateFlow()

    private val _loadingRepos = MutableStateFlow(false)
    val loadingRepos: StateFlow<Boolean> = _loadingRepos.asStateFlow()

    private val _reposError = MutableStateFlow<Throwable?>(null)
    val reposError: StateFlow<Throwable?> = _reposError.asStateFlow()

    private val _accounts = MutableStateFlow<List<TokenStore.Account>>(tokens.accounts())
    val accounts: StateFlow<List<TokenStore.Account>> = _accounts.asStateFlow()

    private val _activeId = MutableStateFlow(tokens.activeId())
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private fun syncAccounts() { _accounts.value = tokens.accounts(); _activeId.value = tokens.activeId() }

    private fun accountId(login: String) = login.lowercase()

    fun start() {
        val token = tokens.read()
        if (token == null) { syncAccounts(); _auth.value = AuthState.SignedOut; return }
        scope.launch {
            try {
                val (user, headers) = api.getUser()
                tokens.renameLegacy(accountId(user.login))
                tokens.saveMeta(TokenStore.Account(accountId(user.login), user.login, user.displayName, user.avatarUrl.orEmpty()))
                syncAccounts()
                publish(user, headers, token)
                _auth.value = AuthState.SignedIn
                refreshRepos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubException) {
                if (e.kind == ErrorKind.Unauthorized) { _tokenRejected.value = true; dropActive() }
                else { _auth.value = AuthState.SignedIn; _reposError.value = e }
            }
        }
    }

    private fun publish(user: GhUser, headers: Headers, token: String) {
        _user.value = user
        val kind = when {
            token.startsWith("github_pat_") -> TokenKind.FineGrained
            token.startsWith("ghp_") -> TokenKind.Classic
            else -> TokenKind.Unknown
        }
        val scopes = headers["x-oauth-scopes"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
        _tokenInfo.value = TokenInfo(kind, scopes, headers["github-authentication-token-expiration"])
    }

    suspend fun connect(rawToken: String) {
        val token = rawToken.trim()
        val (user, headers) = api.getUser(token)
        val id = accountId(user.login)
        tokens.save(id, token)
        _tokenRejected.value = false
        tokens.saveMeta(TokenStore.Account(id, user.login, user.displayName, user.avatarUrl.orEmpty()))
        clearState()
        syncAccounts()
        publish(user, headers, token)
        _auth.value = AuthState.SignedIn
        scope.launch { refreshRepos() }
    }

    private fun clearState() {
        _user.value = null; _tokenInfo.value = null; _repos.value = emptyList(); _reposError.value = null
    }

    fun switchTo(id: String) {
        if (id == tokens.activeId()) return
        tokens.setActive(id)
        clearState()
        syncAccounts()
        _auth.value = AuthState.Checking
        start()
    }

    fun removeAccount(id: String) {
        val wasActive = id == tokens.activeId()
        tokens.remove(id)
        syncAccounts()
        if (!wasActive) return
        clearState()
        if (tokens.hasToken()) { _auth.value = AuthState.Checking; start() } else _auth.value = AuthState.SignedOut
    }

    private fun dropActive() { tokens.activeId()?.let { removeAccount(it) } ?: run { _auth.value = AuthState.SignedOut } }

    fun setUser(u: GhUser) { _user.value = u }

    fun disconnect() { dropActive() }

    suspend fun refreshRepos() {
        _loadingRepos.value = true
        _reposError.value = null
        try {
            _repos.value = api.listRepos()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _reposError.value = e
            if (e is GitHubException && e.kind == ErrorKind.Unauthorized) disconnect()
        } finally {
            _loadingRepos.value = false
        }
    }

    private var soon: kotlinx.coroutines.Job? = null

    fun refreshSoon() {
        soon?.cancel()
        soon = scope.launch { kotlinx.coroutines.delay(2500); if (_user.value != null) refreshRepos() }
    }

    fun refreshReposAsync() { if (_user.value == null && tokens.hasToken()) start() else scope.launch { refreshRepos() } }
}
