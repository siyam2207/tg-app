package com.siyam.tgapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val layout by vm.layout.collectAsStateWithLifecycle()
            val upload by vm.uploader.state.collectAsStateWithLifecycle()
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect { view.keepScreenOn = upload.running }
            AppTheme(layout.accent, layout.amoled, layout.accentHex, layout.fontScale) {
                Surface(Modifier.fillMaxSize()) { App(vm) }
            }
        }
    }
}
