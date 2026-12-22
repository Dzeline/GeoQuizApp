package com.example.geoquiz.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.geoquiz.data.local.database.GeoQuizDatabase
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.repository.MessageRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the Room database on a device or emulator, using a throwaway in-memory copy. */
@RunWith(AndroidJUnit4::class)
class GeoQuizDatabaseTest {

    private lateinit var db: GeoQuizDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GeoQuizDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun locationLogs_areReturnedNewestFirst() = runBlocking {
        val dao = db.locationLogDao()
        dao.insertLog(LocationLogEntity(timestamp = 1_000, latitude = 12.34, longitude = 56.78, accuracy = 5.5f, signalDbm = -85, timingAdvance = 7))
        dao.insertLog(LocationLogEntity(timestamp = 2_000, latitude = -1.28, longitude = 36.81, accuracy = 10f, signalDbm = -90, timingAdvance = 2))

        val logs = dao.getAllLogs().first()

        assertEquals(2, logs.size)
        assertEquals(2_000L, logs[0].timestamp)
        assertEquals(12.34, logs[1].latitude, 1e-9)
        assertEquals(-85, logs[1].signalDbm)
    }

    @Test
    fun messagesForContact_matchLocalAndInternationalNumbers() = runBlocking {
        val repository = MessageRepositoryImpl(db.messageDao())
        repository.insertMessage(MessageEntity.outgoing(to = "0712345678", text = "Hello", timestamp = 1))
        repository.insertMessage(MessageEntity.incoming(from = "+254712345678", text = "On my way", timestamp = 2))
        repository.insertMessage(MessageEntity.incoming(from = "0799999999", text = "Someone else", timestamp = 3))

        val thread = repository.getMessagesForContact("0712345678").first()

        assertEquals(listOf("Hello", "On my way"), thread.map { it.message })
    }
}
