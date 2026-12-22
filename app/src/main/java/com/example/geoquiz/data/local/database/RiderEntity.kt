package com.example.geoquiz.data.local.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A rider saved on this phone.
 *
 * Keep the property order and types unchanged: they define the table schema (database version 2).
 */
@Entity(tableName = "Riders")
data class RiderEntity(
    @PrimaryKey
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String,

    @ColumnInfo(name = "name")
    val name: String?,

    @ColumnInfo(name = "is_available")
    val isAvailable: Boolean,
)
