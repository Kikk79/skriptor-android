package com.skriptor.android.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

sealed interface RecordingState {
    data object Idle : RecordingState
    data class Recording(val startedAt: Long) : RecordingState
    data class Failed(val message: String) : RecordingState
    /** Fertige Aufnahme — das ViewModel uebernimmt sie einmalig und setzt danach auf Idle. */
    data class Finished(val file: File) : RecordingState
}

/**
 * Prozessweiter Zustand der laufenden Aufnahme. Der [RecordingService] schreibt,
 * ViewModel und UI lesen — so laeuft die Aufnahme bei ausgeschaltetem Bildschirm,
 * Drehung oder geschlossener Oberflaeche weiter.
 */
object RecordingBus {
    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    fun set(state: RecordingState) {
        _state.value = state
    }

    fun clear() {
        _state.value = RecordingState.Idle
    }
}
