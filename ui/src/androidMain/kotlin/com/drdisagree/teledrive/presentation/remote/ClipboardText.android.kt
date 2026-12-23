package com.drdisagree.teledrive.presentation.remote

import androidx.compose.ui.platform.ClipEntry

internal actual fun readPlainTextClipEntry(entry: ClipEntry?): String? {
    val data = entry?.clipData ?: return null
    if (data.itemCount == 0) return null
    return data.getItemAt(0)?.text?.toString()
}
