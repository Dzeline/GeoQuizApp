package com.example.geoquiz.data.local.repository

import com.example.geoquiz.data.local.database.LocationLogDao
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.MessageDao
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderDao
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.data.local.database.isWith
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class MessageRepositoryImpl @Inject constructor(
    private val messageDao: MessageDao,
) : MessageRepository {

    override fun getAllMessages(): Flow<List<MessageEntity>> = messageDao.getAllMessages()

    override fun getMessagesForContact(contactPhone: String): Flow<List<MessageEntity>> =
        messageDao.getAllMessages().map { messages -> messages.filter { it.isWith(contactPhone) } }

    override suspend fun insertMessage(message: MessageEntity) {
        if (message.message.isBlank()) return
        messageDao.insertMessage(message)
    }
}

class LocationLogRepositoryImpl @Inject constructor(
    private val locationLogDao: LocationLogDao,
) : LocationLogRepository {

    override fun getAllLogs(): Flow<List<LocationLogEntity>> = locationLogDao.getAllLogs()

    override suspend fun insertLog(log: LocationLogEntity) {
        locationLogDao.insertLog(log)
    }
}

class RiderRepositoryImpl @Inject constructor(
    private val riderDao: RiderDao,
) : RiderRepository {

    override fun getAllRiders(): Flow<List<RiderEntity>> = riderDao.getAllRiders()

    override suspend fun insertRider(rider: RiderEntity) {
        riderDao.insertRider(rider)
    }
}
