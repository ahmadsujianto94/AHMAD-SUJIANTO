package com.example.music

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeviceMusicState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val appName: String = "",
    val fromExternalPlayer: Boolean = false,
    val updatedAtMillis: Long = 0L
)

object MusicMonitorBus {
    private val _state = MutableStateFlow(DeviceMusicState())
    val state: StateFlow<DeviceMusicState> = _state.asStateFlow()

    fun update(newState: DeviceMusicState) {
        _state.value = newState
    }

    fun clear() {
        _state.value = DeviceMusicState()
    }
}
