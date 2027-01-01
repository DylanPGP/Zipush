package com.zipush.app

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.zipush.app.data.notify.RunRef
import com.zipush.app.ui.ZipushRoot

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Con los 3 botones de Android, el sistema pinta por defecto una banda translúcida detrás de ellos.
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val container = (application as ZipushApp).container
        if (savedInstanceState == null) container.openRun.value = RunRef.from(intent)
        setContent { ZipushRoot(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        RunRef.from(intent)?.let { (application as ZipushApp).container.openRun.value = it }
    }
}
