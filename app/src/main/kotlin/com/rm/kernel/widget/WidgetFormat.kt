package com.rm.kernel.widget

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatUpdatedTime(millis: Long): String {
    if (millis <= 0L) return "--"
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}
