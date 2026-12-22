package com.drdisagree.teledrive.presentation.remote

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun readPlainTextClipEntry(entry: ClipEntry?): String? {
    val transferable = entry?.nativeClipEntry as? Transferable ?: return null
    if (!transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) return null
    return runCatching {
        transferable.getTransferData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
}
