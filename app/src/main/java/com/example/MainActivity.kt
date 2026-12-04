package com.example

import android.content.ComponentCallbacks2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.editor.SyntaxHighlighter
import com.example.ui.SpckIdeApp
import com.example.util.DevicePerformanceProfile

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        DevicePerformanceProfile.init(applicationContext)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Eliminate full-screen window background overdraw behind Compose's opaque UI surface
        window.setBackgroundDrawable(null)
        setContent {
            SpckIdeApp()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            SyntaxHighlighter.trimMemory()
        }
    }
}
