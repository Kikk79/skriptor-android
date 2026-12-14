package com.skriptor.android.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface JobState {
    data object Idle : JobState
    data class Running(val title: String, val stage: String) : JobState
    data class Failed(val title: String, val message: String) : JobState
    /** Fertig — die UI navigiert einmalig zur Sitzung und setzt danach auf Idle. */
    data class Done(val sessionId: String) : JobState
}

/**
 * Prozessweiter Zustand des laufenden Transkriptionsauftrags. Der Service
 * schreibt, ViewModel und UI lesen — so ueberlebt der Auftrag das Schliessen
 * der Oberflaeche, und sie findet beim Wiederoeffnen den aktuellen Stand vor.
 */
object JobBus {
    private val _state = MutableStateFlow<JobState>(JobState.Idle)
    val state: StateFlow<JobState> = _state.asStateFlow()

    fun set(state: JobState) {
        _state.value = state
    }

    fun clear() {
        _state.value = JobState.Idle
    }
}
