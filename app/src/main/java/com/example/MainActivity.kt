package com.example

import android.content.ComponentCallbacks2
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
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
        // Eliminate full-screen window background overdraw and disable any window blur/compositor effects
        window.setBackgroundDrawable(null)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundBlurRadius(0)
        }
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
