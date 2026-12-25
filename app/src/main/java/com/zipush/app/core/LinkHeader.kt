package com.zipush.app.core

object LinkHeader {
    private val last = Regex("<[^>]*[?&]page=(\\d+)[^>]*>;\\s*rel=\"last\"")

    fun lastPage(header: String?): Int? = header?.let { last.find(it) }?.groupValues?.get(1)?.toIntOrNull()
}
