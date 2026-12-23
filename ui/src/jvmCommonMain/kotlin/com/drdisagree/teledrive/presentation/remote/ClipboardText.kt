package com.drdisagree.teledrive.presentation.remote

import androidx.compose.ui.platform.ClipEntry

internal expect fun readPlainTextClipEntry(entry: ClipEntry?): String?
