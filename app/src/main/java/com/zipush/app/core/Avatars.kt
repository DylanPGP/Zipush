package com.zipush.app.core

object Avatars {
    const val PX = 400

    fun sized(url: String?): String? {
        if (url.isNullOrBlank() || url == "null") return null
        if (!url.startsWith("https://avatars.githubusercontent.com/")) return url
        val base = url.substringBefore('?')
        val keep = url.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !it.startsWith("s=") && !it.startsWith("size=") }
        return base + "?" + (keep + "s=$PX").joinToString("&")
    }

    private val LOGIN = Regex("[A-Za-z0-9-]{1,39}")

    fun of(url: String?, login: String?): String? =
        sized(url) ?: login?.takeIf { LOGIN.matches(it) }?.let { sized("https://avatars.githubusercontent.com/$it") }

    fun initial(name: String): String {
        val t = name.trim().trimStart('@')
        if (t.isEmpty()) return ""
        return String(Character.toChars(t.codePointAt(0))).uppercase()
    }
}
