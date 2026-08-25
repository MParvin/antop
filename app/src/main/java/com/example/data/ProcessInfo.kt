package com.example.data

import android.graphics.drawable.Drawable

/**
 * Representation of a process or app displayed in the UI.
 */
data class ProcessInfo(
    val pid: Int, // Heuristic PID or real PID
    val packageName: String,
    val appName: String,
    val icon: Drawable? = null,
    val cpuPercent: Double? = null, // null in Standard Mode
    val memorySizeMB: Long? = null, // null in Standard Mode
    val isSystemApp: Boolean = false,
    val lastActiveTime: Long = 0L,
    val isActiveNotification: Boolean = false
)

/**
 * Internal model representing raw process details parsed from a shell command output.
 */
data class ParsedProcess(
    val pid: Int,
    val name: String,
    val cpuPercent: Double,
    val memorySizeKb: Long
)
