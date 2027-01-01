package com.zenkit.reader

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.reader.domain.ThemeMode
import com.zenkit.reader.ui.ReaderApp
import com.zenkit.reader.ui.ReaderViewModel
import com.zenkit.reader.ui.theme.ReaderTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ReaderViewModel by viewModels {
        val container = (application as ReaderApplication).container
        ReaderViewModel.factory(
            repository = container.repository,
            settingsStore = container.settingsStore,
            importer = container.importer,
            contentLoader = container.contentLoader,
            groupRepository = container.groupRepository,
            fontRepository = container.fontRepository,
            fontImporter = container.fontImporter,
            sourceRepository = container.sourceRepository,
            onlineLibrary = container.onlineLibrary,
            ttsEngineFactory = container.ttsEngineFactory,
            backupManager = container.backupManager,
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val direction = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            else -> 0
        }
        if (direction != 0) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (viewModel.consumeVolumeKey(direction, repeat = event.repeatCount > 0)) {
                    return true
                }
                KeyEvent.ACTION_UP -> if (viewModel.isVolumeKeyPagingActive()) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val shelfState by viewModel.shelfState.collectAsStateWithLifecycle()
            val darkTheme = when (shelfState.settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Keep status / navigation bar icon contrast in sync with the in-app theme,
            // including when the user forces light or dark against the system setting.
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
            }
            ReaderTheme(darkTheme = darkTheme) {
                ReaderApp(viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 切到后台或来电遮挡时暂停听书并保存阅读进度。
        viewModel.onAppStopped()
    }
}
