package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Runtime hardware tier detector that tunes RonIDE's syntax highlighting, undo budgets,
 * terminal scrollback, Compose animations, and X11 frame pacing so low-end Android devices
 * (2-3 GB RAM or <=4 CPU cores) stay fluid with zero jank or GC pauses.
 */
object DevicePerformanceProfile {

    @Volatile
    private var initialized = false

    @Volatile
    var isLowEndDevice: Boolean = false
        private set

    fun init(context: Context) {
        if (initialized) return
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRamFlag = am?.isLowRamDevice == true
        val memInfo = ActivityManager.MemoryInfo()
        val totalMemBytes = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem
        } else 0L
        val cpuCores = Runtime.getRuntime().availableProcessors()

        isLowEndDevice = lowRamFlag ||
            (totalMemBytes in 1L..3_600_000_000L) ||
            cpuCores <= 4 ||
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1

        initialized = true
    }

    val maxSyntaxHighlightChars: Int
        get() = if (isLowEndDevice) 9_000 else 20_000

    val maxDiagnosticsChars: Int
        get() = if (isLowEndDevice) 35_000 else 80_000

    val completionDebounceMs: Long
        get() = if (isLowEndDevice) 140L else 85L

    val diagnosticsDebounceMs: Long
        get() = if (isLowEndDevice) 600L else 380L

    val maxUndoHistory: Int
        get() = if (isLowEndDevice) 14 else 40

    val terminalTranscriptRows: Int
        get() = if (isLowEndDevice) 750 else 2000

    val terminalRedrawIntervalMs: Long
        get() = if (isLowEndDevice) 33L else 16L

    val extensionsPageSize: Int
        get() = if (isLowEndDevice) 35 else 80

    val x11DefaultWidth: Int
        get() = if (isLowEndDevice) 960 else 1280

    val x11DefaultHeight: Int
        get() = if (isLowEndDevice) 540 else 720
}
