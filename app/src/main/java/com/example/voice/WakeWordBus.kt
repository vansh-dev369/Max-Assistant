package com.example.voice

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class WakeTriggerEvent(
    val inlineCommand: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

object WakeWordBus {
    private val _wakeEvents = MutableSharedFlow<WakeTriggerEvent>(extraBufferCapacity = 4)
    val wakeEvents: SharedFlow<WakeTriggerEvent> = _wakeEvents.asSharedFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isPausedForCommand = MutableStateFlow(false)
    val isPausedForCommand: StateFlow<Boolean> = _isPausedForCommand.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun setPausedForCommand(paused: Boolean) {
        _isPausedForCommand.value = paused
    }

    fun emitWakeTriggered(inlineCommand: String? = null) {
        _wakeEvents.tryEmit(WakeTriggerEvent(inlineCommand = inlineCommand))
    }
}
