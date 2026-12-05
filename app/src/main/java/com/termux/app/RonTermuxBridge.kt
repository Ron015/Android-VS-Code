package com.termux.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.termux.shared.file.FileUtils
import com.termux.shared.termux.TermuxConstants
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Package-level bridge inside `com.termux.app` to invoke [TermuxInstaller]
 * and launch [TermuxActivity] from RonIDE, including automatic in-place prefix relocation
 * for existing installations whose extracted scripts still reference `/data/data/com.termux/files`.
 */
object RonTermuxBridge {

    private val setupInProgress = AtomicBoolean(false)

    fun isBootstrapExtracted(): Boolean {
        val binDir = TermuxConstants.TERMUX_BIN_PREFIX_DIR
        return File(binDir, "bash").exists() ||
            File(binDir, "sh").exists() ||
            File(binDir, "pkg").exists() ||
            File(binDir, "apt").exists()
    }

    fun isBootstrapReady(): Boolean {
        val prefixDir = TermuxConstants.TERMUX_PREFIX_DIR
        return isBootstrapExtracted() && File(prefixDir, ".ronide_bootstrap_v1").exists()
    }

    fun setupBootstrapIfNeeded(activity: Activity, onReady: () -> Unit) {
        if (isBootstrapReady()) {
            onReady()
            return
        }
        if (!setupInProgress.compareAndSet(false, true)) {
            return
        }

        val prefixDir = TermuxConstants.TERMUX_PREFIX_DIR
        // Case 1: Bootstrap was already extracted on an earlier run, just missing com.ron.ide path relocation
        if (isBootstrapExtracted()) {
            Thread {
                try {
                    TermuxInstaller.relocatePrefixScripts(prefixDir)
                } finally {
                    setupInProgress.set(false)
                    activity.runOnUiThread { onReady() }
                }
            }.start()
            return
        }

        // Case 2: Stale/empty prefix without binaries — delete so TermuxInstaller extracts cleanly
        if (prefixDir.exists()) {
            FileUtils.deleteFile("stale empty termux prefix", prefixDir.absolutePath, true)
        }
        TermuxInstaller.setupBootstrapIfNeeded(activity) {
            setupInProgress.set(false)
            onReady()
        }
    }

    fun setupBootstrapSync(
        context: Context,
        onProgress: (percent: Int, detail: String) -> Unit
    ): String? {
        return TermuxInstaller.setupBootstrapSync(context) { percent, detail ->
            onProgress(percent, detail)
        }
    }

    fun setupStorageSymlinksSync(context: Context): String? {
        return TermuxInstaller.setupStorageSymlinksSync(context)
    }

    fun ensureOfficialAptConfig(prefixDir: File) {
        TermuxInstaller.ensureOfficialAptConfig(prefixDir)
    }

    fun relocatePrefixScripts(prefixDir: File) {
        TermuxInstaller.relocatePrefixScripts(prefixDir)
    }

    fun launchNativeTermuxActivity(context: Context) {
        val intent = Intent(context, TermuxActivity::class.java).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }
}
