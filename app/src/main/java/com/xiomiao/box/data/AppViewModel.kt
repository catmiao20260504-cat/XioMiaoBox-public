package com.xiomiao.box.data

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xiomiao.box.audio.UiSounds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)
    private val wallpaperStore = WallpaperStore(app)

    val sounds = UiSounds(app)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _wallpaper = MutableStateFlow<ImageBitmap?>(null)
    val wallpaper: StateFlow<ImageBitmap?> = _wallpaper.asStateFlow()

    init {
        viewModelScope.launch {
            _settings.value = repo.load()
            _settings.debounce(300).collect { repo.save(it) }
        }

        viewModelScope.launch {
            _settings.map { it.wallpaperVersion }.distinctUntilChanged().collect { v ->
                _wallpaper.value = if (v == 0L) null else wallpaperStore.load()
            }
        }
        viewModelScope.launch {
            _settings.collect {
                sounds.enabled = it.soundEnabled
                sounds.volume = it.soundVolume
            }
        }
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        _settings.value = transform(_settings.value)
    }

    fun importWallpaper(uri: Uri) {
        viewModelScope.launch {
            if (wallpaperStore.import(uri)) {
                update {
                    it.copy(
                        wallpaperVersion = System.currentTimeMillis(),
                        background = BackgroundStyle.Custom,
                    )
                }
            }
        }
    }

    fun clearWallpaper() {
        wallpaperStore.clear()
        update {
            it.copy(
                wallpaperVersion = 0L,
                background = if (it.background == BackgroundStyle.Custom) BackgroundStyle.Aurora else it.background,
            )
        }
    }

    override fun onCleared() {
        sounds.release()
    }
}
