package com.eveai.app

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eveai.app.ui.ChatScreen
import com.eveai.app.ui.EveTheme
import com.eveai.app.ui.SettingsScreen

class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val s by vm.settings.collectAsStateWithLifecycle()
            EveTheme(themeMode = s.theme, dynamic = s.dynamic) {
                var showSettings by rememberSaveable { mutableStateOf(false) }
                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(vm) { showSettings = false }
                } else ChatScreen(vm) { showSettings = true }
                com.eveai.app.updater.UpdateHost()
            }
        }
        if (savedInstanceState == null) com.eveai.app.updater.AppUpdater.onLaunch(this)
    }

    override fun onResume() {
        super.onResume()
        com.eveai.app.updater.AppUpdater.onResume(this)
    }
}
