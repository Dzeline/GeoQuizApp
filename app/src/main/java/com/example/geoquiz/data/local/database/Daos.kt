package com.example.geoquiz.data.local.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Chat messages sent and received by SMS. */
@Dao
interface MessageDao {
    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    /** All messages, oldest first. Emits again whenever the table changes. */
    @Query("SELECT * FROM Messages ORDER BY timestamp ASC")
    fun getAllMessages(): Flow<List<MessageEntity>>
}

/** Locations measured on this phone or received by SMS. */
@Dao
interface LocationLogDao {
    @Insert
    suspend fun insertLog(log: LocationLogEntity): Long

    /** All logs, newest first. Emits again whenever the table changes. */
    @Query("SELECT * FROM Location_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<LocationLogEntity>>
}

/** Riders saved on this phone. */
@Dao
interface RiderDao {
    @Query("SELECT * FROM Riders ORDER BY name COLLATE NOCASE")
    fun getAllRiders(): Flow<List<RiderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRider(rider: RiderEntity)
}
