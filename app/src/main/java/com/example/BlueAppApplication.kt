package com.example

import android.app.Application
import androidx.room.Room
import com.example.ble.AlarmAudioController
import com.example.ble.BleDeviceDiscoveryManager
import com.example.ble.MonitoringStateHolder
import com.example.data.local.BlueAppDatabase
import com.example.data.repository.SecurityHistoryRepository
import com.example.data.repository.SecurityPreferencesRepository

class BlueAppApplication : Application() {

    val database: BlueAppDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            BlueAppDatabase::class.java,
            "blueapp_security.db"
        ).build()
    }

    val preferencesRepository: SecurityPreferencesRepository by lazy {
        SecurityPreferencesRepository(applicationContext)
    }

    val historyRepository: SecurityHistoryRepository by lazy {
        SecurityHistoryRepository(database.securityEventDao())
    }

    val monitoringStateHolder: MonitoringStateHolder by lazy {
        MonitoringStateHolder()
    }

    val discoveryManager: BleDeviceDiscoveryManager by lazy {
        BleDeviceDiscoveryManager(applicationContext)
    }

    val alarmAudioController: AlarmAudioController by lazy {
        AlarmAudioController(applicationContext)
    }
}
