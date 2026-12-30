package com.emaki.download

import android.os.StatFs
import com.emaki.domain.download.DiskSpaceProbe
import java.io.File

/** Uses [StatFs] on the nearest existing ancestor of the download directory; fails open. */
class AndroidDiskSpaceProbe : DiskSpaceProbe {
    override fun availableBytes(directory: File): Long {
        var current: File? = directory
        while (current != null && !current.exists()) current = current.parentFile
        val target = current ?: return Long.MAX_VALUE
        return runCatching { StatFs(target.absolutePath).availableBytes }
            .getOrDefault(Long.MAX_VALUE)
    }
}
