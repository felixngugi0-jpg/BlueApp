package com.example.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.os.Build
import com.example.model.IdentifierReliability
import com.example.model.ScannedBleDevice
import com.example.model.TargetDevice

object BleFingerprintMatcher {

    @SuppressLint("MissingPermission")
    fun fromScanResult(result: ScanResult, nowMillis: Long = System.currentTimeMillis()): ScannedBleDevice {
        val device = result.device
        val record = result.scanRecord
        val address = device.address ?: "00:00:00:00:00:00"
        val advertisedName = record?.deviceName?.takeIf { it.isNotBlank() }
            ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }

        val serviceUuids = record?.serviceUuids
            ?.map { it.uuid.toString().lowercase() }
            ?.distinct()
            ?.sorted()
            ?: emptyList()

        val manufacturerInfo = extractManufacturerData(record)
        val serviceDataHex = extractServiceData(record)
        val isConnectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.isConnectable
        } else {
            null
        }
        val txPower = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }

        val (reliability, reason) = assessReliability(
            address = address,
            name = advertisedName,
            serviceUuids = serviceUuids,
            manufacturerId = manufacturerInfo.first,
            manufacturerPayloadHex = manufacturerInfo.second,
            serviceDataHex = serviceDataHex
        )

        return ScannedBleDevice(
            address = address,
            name = advertisedName,
            rssi = result.rssi,
            isConnectable = isConnectable,
            serviceUuids = serviceUuids,
            manufacturerDataHex = manufacturerInfo.third,
            serviceDataHex = serviceDataHex,
            txPowerLevel = txPower,
            lastSeenMillis = nowMillis,
            reliability = reliability,
            reliabilityReason = reason
        )
    }

    fun assessReliability(
        address: String,
        name: String?,
        serviceUuids: List<String>,
        manufacturerId: Int?,
        manufacturerPayloadHex: String?,
        serviceDataHex: String?
    ): Pair<IdentifierReliability, String> {
        val isAppleContinuity = manufacturerId == 0x004C &&
            !(manufacturerPayloadHex?.startsWith("0215") == true)
        val isGoogleRotating = manufacturerId == 0x00E0 && serviceUuids.isEmpty()
        val isIBeacon = manufacturerId == 0x004C && manufacturerPayloadHex?.startsWith("0215") == true
        val macLooksRandomized = isLikelyRandomPrivateAddress(address)

        return when {
            isIBeacon -> IdentifierReliability.HIGH to
                "Fixed iBeacon UUID payload detected. Reliably tracked even if MAC address changes."

            serviceUuids.isNotEmpty() -> IdentifierReliability.HIGH to
                "Distinctive BLE Service UUID advertised. Trackable across sessions and address rotations."

            !manufacturerPayloadHex.isNullOrBlank() && !isAppleContinuity && !isGoogleRotating ->
                IdentifierReliability.HIGH to
                    "Stable manufacturer beacon payload detected. Suitable for motorbike anti-theft tracking."

            !serviceDataHex.isNullOrBlank() -> IdentifierReliability.HIGH to
                "Distinctive BLE service data payload advertised."

            !name.isNullOrBlank() && !macLooksRandomized -> IdentifierReliability.MEDIUM to
                "Identified by device name and static MAC address. Verify beacon stays fixed."

            !name.isNullOrBlank() -> IdentifierReliability.MEDIUM to
                "Device has a name, but its MAC address may rotate. A dedicated beacon with a Service UUID is safer."

            else -> IdentifierReliability.LOW_RANDOM_RISK to
                "Unnamed device without stable UUIDs or fixed beacon data. Address randomization can cause false theft alerts."
        }
    }

    fun isLikelyRandomPrivateAddress(address: String): Boolean {
        val firstOctet = address.split(":").firstOrNull()?.toIntOrNull(16) ?: return false
        // In BLE, top 2 bits of MSB: 00 = Non-resolvable private, 01 = Resolvable private
        val topBits = firstOctet and 0xC0
        return topBits == 0x40 || topBits == 0x00
    }

    fun matchesTarget(candidate: ScannedBleDevice, target: TargetDevice): Boolean {
        val sameMac = candidate.address.equals(target.address, ignoreCase = true)
        if (sameMac) {
            // If both advertise service UUIDs and they have zero overlap, guard against rare collision
            if (target.serviceUuids.isNotEmpty() && candidate.serviceUuids.isNotEmpty()) {
                return candidate.serviceUuids.any { it in target.serviceUuids }
            }
            return true
        }

        // MAC changed (randomized address fallback): match on distinctive stable advertised identifiers
        if (!target.manufacturerDataHex.isNullOrBlank() &&
            target.manufacturerDataHex == candidate.manufacturerDataHex
        ) {
            val targetName = target.advertisedName?.takeIf { it.isNotBlank() }
            if (targetName == null || targetName == candidate.name) {
                return true
            }
        }

        if (target.serviceUuids.isNotEmpty() &&
            candidate.serviceUuids.containsAll(target.serviceUuids)
        ) {
            val nameMatch = !target.advertisedName.isNullOrBlank() &&
                target.advertisedName == candidate.name
            val serviceDataMatch = !target.serviceDataHex.isNullOrBlank() &&
                target.serviceDataHex == candidate.serviceDataHex
            if (nameMatch || serviceDataMatch) {
                return true
            }
        }

        return false
    }

    private fun extractManufacturerData(record: ScanRecord?): Triple<Int?, String?, String?> {
        val sparse = record?.manufacturerSpecificData ?: return Triple(null, null, null)
        if (sparse.size() == 0) return Triple(null, null, null)
        var primaryId: Int? = null
        var primaryPayload: String? = null
        val entries = mutableListOf<String>()
        for (i in 0 until sparse.size()) {
            val key = sparse.keyAt(i)
            val bytes = sparse.valueAt(i) ?: continue
            val hex = bytes.toHexString()
            if (primaryId == null) {
                primaryId = key
                primaryPayload = hex
            }
            entries.add("0x${key.toString(16).padStart(4, '0').uppercase()}:$hex")
        }
        return Triple(primaryId, primaryPayload, entries.sorted().joinToString("|").ifEmpty { null })
    }

    private fun extractServiceData(record: ScanRecord?): String? {
        val map = record?.serviceData ?: return null
        if (map.isEmpty()) return null
        return map.entries
            .sortedBy { it.key.uuid.toString() }
            .joinToString("|") { (uuid, bytes) ->
                "${uuid.uuid.toString().lowercase()}:${bytes.toHexString()}"
            }
            .ifEmpty { null }
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02X".format(it) }
}
