package com.example.util

import java.text.DateFormat
import java.text.DecimalFormat
import java.util.Date
import kotlin.math.log10
import kotlin.math.pow

object Formatters {
    private val sizeUnits = arrayOf("B", "KB", "MB", "GB", "TB")
    private val decimalFormat = DecimalFormat("#,##0.##")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt()
            .coerceIn(0, sizeUnits.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return "${decimalFormat.format(value)} ${sizeUnits[digitGroups]}"
    }

    fun formatDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return "—"
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(timestampMs))
    }

    fun formatShortDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return "—"
        return DateFormat.getDateInstance(DateFormat.MEDIUM)
            .format(Date(timestampMs))
    }
}
