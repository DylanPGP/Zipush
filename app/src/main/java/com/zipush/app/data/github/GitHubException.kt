package com.zipush.app.data.github

enum class ErrorKind { Unauthorized, Forbidden, RateLimited, NotFound, Conflict, Validation, Network, Other }

class GitHubException(
    val kind: ErrorKind,
    val httpCode: Int,
    override val message: String,
    val acceptedPermissions: String? = null,
    val resetEpochSeconds: Long? = null
) : Exception(message) {
    val isEmptyRepository: Boolean
        get() = (kind == ErrorKind.Conflict || kind == ErrorKind.NotFound) && message.contains("empty", ignoreCase = true)
}
