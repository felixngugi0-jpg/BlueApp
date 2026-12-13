package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

enum class SecurityEventType(val label: String) {
    MONITORING_STARTED("Monitoring Started"),
    MONITORING_STOPPED("Monitoring Stopped"),
    DEVICE_DETECTED("Device Detected"),
    DEVICE_LOST("Device Lost"),
    ALARM_ACTIVATED("Alarm Activated"),
    ALARM_SILENCED("Alarm Silenced"),
    DEVICE_RECONNECTED("Device Detected Again"),
    MONITORING_ERROR("Monitoring Error")
}

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val eventType: String,
    val deviceName: String,
    val deviceIdentifier: String,
    val details: String,
    val rssi: Int? = null
)

@Dao
interface SecurityEventDao {
    @Query("SELECT * FROM security_events ORDER BY timestampMillis DESC, id DESC")
    fun observeAllEvents(): Flow<List<SecurityEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: SecurityEventEntity)

    @Query("DELETE FROM security_events")
    suspend fun clearAllEvents()
}

@Database(
    entities = [SecurityEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class BlueAppDatabase : RoomDatabase() {
    abstract fun securityEventDao(): SecurityEventDao
}
