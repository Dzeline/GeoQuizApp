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

/** Other phones' public keys for encrypted locations. */
@Dao
interface ContactKeyDao {
    @Query("SELECT * FROM Contact_keys WHERE phone_key = :phoneKey")
    suspend fun get(phoneKey: String): ContactKeyEntity?

    @Query("SELECT * FROM Contact_keys WHERE phone_key = :phoneKey")
    fun observe(phoneKey: String): Flow<ContactKeyEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(key: ContactKeyEntity)
}

/** Places on this phone's own local map. */
@Dao
interface PlaceDao {
    @Query("SELECT * FROM Places ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM Places WHERE id = :id")
    suspend fun get(id: Int): PlaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: PlaceEntity): Long

    @Query("DELETE FROM Places WHERE id = :id")
    suspend fun delete(id: Int)
}

/** Signal fingerprints recorded in the positioning lab. */
@Dao
interface FingerprintDao {
    @Query("SELECT * FROM Fingerprints ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<FingerprintEntity>>

    @Insert
    suspend fun insert(fingerprint: FingerprintEntity): Long

    @Query("DELETE FROM Fingerprints WHERE id = :id")
    suspend fun delete(id: Int)

    @Query("DELETE FROM Fingerprints")
    suspend fun deleteAll()
}

/** Riders saved on this phone. */
@Dao
interface RiderDao {
    @Query("SELECT * FROM Riders ORDER BY name COLLATE NOCASE")
    fun getAllRiders(): Flow<List<RiderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRider(rider: RiderEntity)
}
