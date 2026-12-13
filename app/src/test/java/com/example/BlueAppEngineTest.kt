package com.example

import com.example.ble.BleFingerprintMatcher
import com.example.ble.EngineAction
import com.example.ble.MonitoringEngineEvaluator
import com.example.model.AlarmState
import com.example.model.AppSettings
import com.example.model.IdentifierReliability
import com.example.model.MonitoringState
import com.example.model.MonitoringStatus
import com.example.model.ScannedBleDevice
import com.example.model.TargetDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueAppEngineTest {

    @Test
    fun `target matches via stable manufacturer data even when MAC randomizes`() {
        val target = TargetDevice(
            address = "4A:11:22:33:44:55",
            advertisedName = "EV-Moto-Beacon",
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            manufacturerDataHex = "0x02E5:AABBCCDD1122",
            reliability = IdentifierReliability.HIGH
        )
        val rotatedCandidate = ScannedBleDevice(
            address = "5E:99:88:77:66:55",
            name = "EV-Moto-Beacon",
            rssi = -58,
            isConnectable = false,
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            manufacturerDataHex = "0x02E5:AABBCCDD1122",
            serviceDataHex = null,
            txPowerLevel = null,
            lastSeenMillis = 1000L,
            reliability = IdentifierReliability.HIGH,
            reliabilityReason = ""
        )
        val unrelatedCandidate = rotatedCandidate.copy(
            address = "AA:BB:CC:DD:EE:FF",
            name = "Other-Device",
            serviceUuids = emptyList(),
            manufacturerDataHex = "0x004C:1234"
        )

        assertTrue(BleFingerprintMatcher.matchesTarget(rotatedCandidate, target))
        assertFalse(BleFingerprintMatcher.matchesTarget(unrelatedCandidate, target))
    }

    @Test
    fun `unnamed device without UUID or beacon payload is flagged as low random risk`() {
        val (reliability, _) = BleFingerprintMatcher.assessReliability(
            address = "52:AA:BB:CC:DD:EE",
            name = null,
            serviceUuids = emptyList(),
            manufacturerId = null,
            manufacturerPayloadHex = null,
            serviceDataHex = null
        )
        assertEquals(IdentifierReliability.LOW_RANDOM_RISK, reliability)
    }

    @Test
    fun `monitoring triggers alarm on timeout, re-alerts after interval, and auto-stops on reconnect`() {
        val settings = AppSettings(
            detectionTimeoutSeconds = 10,
            realertIntervalSeconds = 30,
            autoStopAlarmOnReconnect = true
        )

        // 1. Initial scan locks signal
        val initial = MonitoringState(status = MonitoringStatus.SCANNING_INITIAL)
        val detected = MonitoringEngineEvaluator.onTargetAdvertisement(initial, rssi = -54, nowMillis = 1000L, settings = settings)
        assertEquals(MonitoringStatus.AVAILABLE, detected.nextState.status)
        assertTrue(EngineAction.LogDeviceDetected in detected.actions)

        // 2. Within timeout (9s): still AVAILABLE, no alarm
        val tickBeforeTimeout = MonitoringEngineEvaluator.onTick(
            current = detected.nextState,
            nowMillis = 10_000L,
            referenceSeenMillis = 1000L,
            lastSilencedMillis = 0L,
            settings = settings
        )
        assertEquals(MonitoringStatus.AVAILABLE, tickBeforeTimeout.nextState.status)
        assertTrue(tickBeforeTimeout.actions.isEmpty())

        // 3. Past 10s timeout: NOT_AVAILABLE + Alarm activated
        val tickTimeout = MonitoringEngineEvaluator.onTick(
            current = tickBeforeTimeout.nextState,
            nowMillis = 11_500L,
            referenceSeenMillis = 1000L,
            lastSilencedMillis = 0L,
            settings = settings
        )
        assertEquals(MonitoringStatus.NOT_AVAILABLE, tickTimeout.nextState.status)
        assertEquals(AlarmState.SOUNDING, tickTimeout.nextState.alarmState)
        assertTrue(EngineAction.LogDeviceLost in tickTimeout.actions)
        assertTrue(EngineAction.TriggerAlarm in tickTimeout.actions)

        // 4. User silences alarm while still missing -> re-alert after 30s
        val silencedState = tickTimeout.nextState.copy(alarmState = AlarmState.SILENCED_STILL_MISSING)
        val tickRealert = MonitoringEngineEvaluator.onTick(
            current = silencedState,
            nowMillis = 42_500L,
            referenceSeenMillis = 1000L,
            lastSilencedMillis = 12_000L,
            settings = settings
        )
        assertEquals(AlarmState.SOUNDING, tickRealert.nextState.alarmState)
        assertTrue(EngineAction.TriggerRealert in tickRealert.actions)

        // 5. Device detected again -> AVAILABLE and auto-stops alarm
        val reconnected = MonitoringEngineEvaluator.onTargetAdvertisement(
            current = tickRealert.nextState,
            rssi = -62,
            nowMillis = 45_000L,
            settings = settings
        )
        assertEquals(MonitoringStatus.AVAILABLE, reconnected.nextState.status)
        assertEquals(AlarmState.IDLE, reconnected.nextState.alarmState)
        assertTrue(EngineAction.LogDeviceReconnected in reconnected.actions)
        assertTrue(EngineAction.StopAlarmOnReconnect in reconnected.actions)
    }

    @Test
    fun `error states do not trigger false theft alarm on tick`() {
        val settings = AppSettings(detectionTimeoutSeconds = 10)
        val btDisabledState = MonitoringState(
            status = MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
            alarmState = AlarmState.IDLE
        )
        val result = MonitoringEngineEvaluator.onTick(
            current = btDisabledState,
            nowMillis = 100_000L,
            referenceSeenMillis = 1_000L,
            lastSilencedMillis = 0L,
            settings = settings
        )
        assertEquals(MonitoringStatus.ERROR_BLUETOOTH_DISABLED, result.nextState.status)
        assertTrue(result.actions.isEmpty())
    }
}
