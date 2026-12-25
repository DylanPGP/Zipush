package com.zipush.app.core

object Limits {
    const val MAX_FILE_BYTES = 30L * 1024 * 1024
    const val MAX_FILES = 20_000
    const val MAX_ZIP_TOTAL_BYTES = 500L * 1024 * 1024
    const val SNIFF_MAX_FILE_BYTES = 256L * 1024
    const val SNIFF_HEAD_BYTES = 64 * 1024
}
