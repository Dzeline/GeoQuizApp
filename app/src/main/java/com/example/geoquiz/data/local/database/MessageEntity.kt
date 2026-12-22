package com.example.geoquiz.data.local.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.geoquiz.util.phoneKey

/**
 * A single chat message exchanged by SMS and kept in the local Room database.
 *
 * Outgoing messages use [SELF] as the sender; incoming messages use [SELF] as the receiver.
 *
 * Keep the property order and types unchanged: they define the table schema (database version 2).
 */
@Entity(tableName = "Messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /** "You" for outgoing messages, otherwise the sender's phone number. */
    @ColumnInfo(name = "sender")
    val sender: String,

    /** Plain-text message body. */
    @ColumnInfo(name = "message")
    val message: String,

    /** When the message was sent or received, in epoch milliseconds. */
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    /** The recipient's phone number for outgoing messages, otherwise "You". */
    @ColumnInfo(name = "receiver")
    val receiver: String,
) {
    companion object {
        /** Marker used for the person using this phone. */
        const val SELF = "You"

        fun outgoing(to: String, text: String, timestamp: Long = System.currentTimeMillis()) =
            MessageEntity(sender = SELF, message = text, timestamp = timestamp, receiver = to)

        fun incoming(from: String, text: String, timestamp: Long = System.currentTimeMillis()) =
            MessageEntity(sender = from, message = text, timestamp = timestamp, receiver = SELF)
    }
}

/** True when this phone sent the message. */
val MessageEntity.isOutgoing: Boolean
    get() = sender.equals(MessageEntity.SELF, ignoreCase = true)

/** The other party's phone number. */
val MessageEntity.contact: String
    get() = if (isOutgoing) receiver else sender

/** True when this message belongs to the conversation with [phone]. */
fun MessageEntity.isWith(phone: String): Boolean = phoneKey(contact) == phoneKey(phone)
