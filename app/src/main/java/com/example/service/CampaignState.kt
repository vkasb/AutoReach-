package com.example.service

import com.example.data.local.entity.ContactEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class CampaignMode { CALL, SMS }

data class CampaignJobConfig(
    val mode: CampaignMode,
    val groupName: String,
    val contacts: List<ContactEntity>,
    val audioFilePath: String = "",
    val answerDelaySec: Int = 3,
    val ringTimeoutSec: Int = 25,
    val cooldownSec: Int = 5,
    val smsTemplate: String = "",
    val smsDelaySec: Int = 3
)

data class CampaignRuntimeState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val mode: CampaignMode? = null,
    val groupName: String = "",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentContactName: String = "",
    val currentContactPhone: String = "",
    val phase: String = "",
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val remainingCooldownSec: Int = 0,
    val lastMessage: String = ""
)

object CampaignCoordinator {
    private val _state = MutableStateFlow(CampaignRuntimeState())
    val state: StateFlow<CampaignRuntimeState> = _state.asStateFlow()

    @Volatile
    var pendingConfig: CampaignJobConfig? = null

    @Volatile
    var stopRequested: Boolean = false

    @Volatile
    var pauseRequested: Boolean = false

    fun updateState(transform: (CampaignRuntimeState) -> CampaignRuntimeState) {
        _state.update(transform)
    }

    fun requestPause() {
        pauseRequested = true
        _state.update { it.copy(isPaused = true, phase = "Paused") }
    }

    fun requestResume() {
        pauseRequested = false
        _state.update { it.copy(isPaused = false) }
    }

    fun requestStop() {
        stopRequested = true
        pauseRequested = false
        _state.update { it.copy(phase = "Stopping...", isPaused = false) }
    }

    fun reset() {
        stopRequested = false
        pauseRequested = false
        _state.value = CampaignRuntimeState()
    }
}
