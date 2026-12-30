package com.emaki.feature.downloads

import androidx.core.content.FileProvider

/** Dedicated provider subclass so the downloads share paths coexist with the reader provider. */
class DownloadsFileProvider : FileProvider()
