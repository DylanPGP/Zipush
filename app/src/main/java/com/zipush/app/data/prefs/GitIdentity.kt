package com.zipush.app.data.prefs

import com.zipush.app.data.github.CommitIdentity
import org.json.JSONObject
import java.time.OffsetDateTime

data class GitIdentity(
    val authorName: String = "",
    val authorEmail: String = "",
    val committerName: String = "",
    val committerEmail: String = "",
    val authorDate: String = "",
    val committerDate: String = "",
    val defaultMessage: String = ""
) {
    enum class Issue { NameWithoutEmail, EmailWithoutName, InvalidEmail, InvalidDate, DateWithoutIdentity }

    fun issues(): Set<Issue> {
        val out = linkedSetOf<Issue>()
        fun check(name: String, email: String) {
            if (name.isNotBlank() && email.isBlank()) out += Issue.NameWithoutEmail
            if (name.isBlank() && email.isNotBlank()) out += Issue.EmailWithoutName
            if (email.isNotBlank() && !EMAIL.matches(email.trim())) out += Issue.InvalidEmail
        }
        check(authorName, authorEmail)
        check(committerName, committerEmail)
        if (authorDate.isNotBlank() && parseDate(authorDate) == null) out += Issue.InvalidDate
        if (committerDate.isNotBlank() && parseDate(committerDate) == null) out += Issue.InvalidDate
        if (authorDate.isNotBlank() && author() == null) out += Issue.DateWithoutIdentity
        if (committerDate.isNotBlank() && committer() == null) out += Issue.DateWithoutIdentity
        return out
    }

    fun author(): JSONObject? = person(authorName, authorEmail, authorDate)

    fun committer(): JSONObject? = person(
        committerName.ifBlank { authorName },
        committerEmail.ifBlank { authorEmail },
        committerDate
    )

    fun toCommitIdentity(): CommitIdentity = CommitIdentity(author(), committer())

    private fun person(name: String, email: String, date: String): JSONObject? {
        if (name.isBlank() || email.isBlank()) return null
        val o = JSONObject().put("name", name.trim()).put("email", email.trim())
        parseDate(date)?.let { o.put("date", it) }
        return o
    }

    companion object {
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        fun parseDate(s: String): String? {
            if (s.isBlank()) return null
            return runCatching { OffsetDateTime.parse(s.trim()).toInstant().toString() }.getOrNull()
        }
    }
}
