package com.example.geoquiz.domain.repository

import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderEntity
import kotlinx.coroutines.flow.Flow

interface MessageRepository {
    /** Every message, oldest first. */
    fun getAllMessages(): Flow<List<MessageEntity>>

    /** Messages exchanged with [contactPhone], oldest first. Matches local and +country forms. */
    fun getMessagesForContact(contactPhone: String): Flow<List<MessageEntity>>

    suspend fun insertMessage(message: MessageEntity)
}

interface LocationLogRepository {
    /** Every location log, newest first. */
    fun getAllLogs(): Flow<List<LocationLogEntity>>

    suspend fun insertLog(log: LocationLogEntity)
}

interface RiderRepository {
    fun getAllRiders(): Flow<List<RiderEntity>>

    suspend fun insertRider(rider: RiderEntity)
}
