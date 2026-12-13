package com.example.ble

import com.example.model.AlarmState
import com.example.model.AppSettings
import com.example.model.MonitoringState
import com.example.model.MonitoringStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface EngineAction {
    data object TriggerAlarm : EngineAction
    data object TriggerRealert : EngineAction
    data object StopAlarmOnReconnect : EngineAction
    data object LogDeviceDetected : EngineAction
    data object LogDeviceLost : EngineAction
    data object LogDeviceReconnected : EngineAction
}

data class EngineStepResult(
    val nextState: MonitoringState,
    val lastAlarmActionMillis: Long,
    val lastSilencedMillis: Long,
    val actions: List<EngineAction>
)

/**
 * Pure state-transition evaluator for BlueApp's BLE security monitoring loop.
 * Keeps timeout, re-alert, reconnection, and error transitions deterministic and unit-testable.
 */
object MonitoringEngineEvaluator {

    fun onTick(
        current: MonitoringState,
        nowMillis: Long,
        referenceSeenMillis: Long,
        lastSilencedMillis: Long,
        settings: AppSettings
    ): EngineStepResult {
        if (current.status != MonitoringStatus.SCANNING_INITIAL &&
            current.status != MonitoringStatus.AVAILABLE &&
            current.status != MonitoringStatus.NOT_AVAILABLE
        ) {
            return EngineStepResult(current, 0L, lastSilencedMillis, emptyList())
        }

        val elapsedSec = ((nowMillis - referenceSeenMillis).coerceAtLeast(0L)) / 1000L
        val timeoutSec = settings.detectionTimeoutSeconds.toLong()
        val actions = mutableListOf<EngineAction>()
        var nextState = current.copy(secondsSinceLastSeen = elapsedSec)
        var newLastAlarmAction = 0L

        if (elapsedSec >= timeoutSec) {
            if (current.status != MonitoringStatus.NOT_AVAILABLE) {
                actions += EngineAction.LogDeviceLost
                actions += EngineAction.TriggerAlarm
                newLastAlarmAction = nowMillis
                nextState = nextState.copy(
                    status = MonitoringStatus.NOT_AVAILABLE,
                    alarmState = AlarmState.SOUNDING,
                    lastLostMillis = nowMillis,
                    currentRssi = null
                )
            } else if (current.alarmState == AlarmState.SILENCED_STILL_MISSING) {
                val silenceElapsedSec = ((nowMillis - lastSilencedMillis).coerceAtLeast(0L)) / 1000L
                if (silenceElapsedSec >= settings.realertIntervalSeconds.toLong()) {
                    actions += EngineAction.TriggerRealert
                    newLastAlarmAction = nowMillis
                    nextState = nextState.copy(
                        alarmState = AlarmState.SOUNDING
                    )
                }
            }
        }

        return EngineStepResult(
            nextState = nextState,
            lastAlarmActionMillis = newLastAlarmAction,
            lastSilencedMillis = lastSilencedMillis,
            actions = actions
        )
    }

    fun onTargetAdvertisement(
        current: MonitoringState,
        rssi: Int,
        nowMillis: Long,
        settings: AppSettings
    ): EngineStepResult {
        val actions = mutableListOf<EngineAction>()
        var nextAlarmState = current.alarmState

        when (current.status) {
            MonitoringStatus.SCANNING_INITIAL -> {
                actions += EngineAction.LogDeviceDetected
            }
            MonitoringStatus.NOT_AVAILABLE -> {
                actions += EngineAction.LogDeviceReconnected
                if (settings.autoStopAlarmOnReconnect && current.alarmState != AlarmState.IDLE) {
                    actions += EngineAction.StopAlarmOnReconnect
                    nextAlarmState = AlarmState.IDLE
                }
            }
            else -> Unit
        }

        val nextState = current.copy(
            status = MonitoringStatus.AVAILABLE,
            alarmState = nextAlarmState,
            currentRssi = rssi,
            lastDetectedMillis = nowMillis,
            secondsSinceLastSeen = 0L,
            errorDetail = null
        )

        return EngineStepResult(
            nextState = nextState,
            lastAlarmActionMillis = 0L,
            lastSilencedMillis = 0L,
            actions = actions
        )
    }
}

class MonitoringStateHolder {
    private val _state = MutableStateFlow(MonitoringState())
    val state: StateFlow<MonitoringState> = _state.asStateFlow()

    fun update(transform: (MonitoringState) -> MonitoringState) {
        _state.value = transform(_state.value)
    }

    fun set(newState: MonitoringState) {
        _state.value = newState
    }
}
