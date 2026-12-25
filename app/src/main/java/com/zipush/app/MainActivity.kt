package com.zipush.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.zipush.app.data.notify.RunRef
import com.zipush.app.ui.ZipushRoot

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ZipushApp).container
        if (savedInstanceState == null) container.openRun.value = RunRef.from(intent)
        setContent { ZipushRoot(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        RunRef.from(intent)?.let { (application as ZipushApp).container.openRun.value = it }
    }
}
