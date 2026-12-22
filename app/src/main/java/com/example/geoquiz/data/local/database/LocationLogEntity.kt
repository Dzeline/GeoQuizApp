package com.example.geoquiz.data.local.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved location, either measured on this phone or received from someone else by SMS.
 *
 * Keep the property order unchanged: it defines the table schema. Version 3 added
 * [source] and [provider] at the end (see GeoQuizDatabase.MIGRATION_2_3).
 */
@Entity(tableName = "Location_logs")
data class LocationLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /** Time of the log in epoch milliseconds. */
    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    /** Estimated accuracy in metres. */
    @ColumnInfo(name = "accuracy")
    val accuracy: Float,

    /** Cell signal strength in dBm, or -999 when unknown. */
    @ColumnInfo(name = "signal_dbm")
    val signalDbm: Int,

    /** LTE timing advance reported by the cell tower, or -1 when unknown. */
    @ColumnInfo(name = "timing_advance")
    val timingAdvance: Int,

    /** Phone number this location was received from by SMS, or null when measured on this phone. */
    @ColumnInfo(name = "source")
    val source: String? = null,

    /** Location provider for this phone's own fixes ("gps", "network", "passive"), if known. */
    @ColumnInfo(name = "provider")
    val provider: String? = null,
)

/** False for the (0, 0) placeholder that failed fixes used to produce. */
val LocationLogEntity.hasCoordinates: Boolean
    get() = latitude != 0.0 || longitude != 0.0

/** True when this phone measured the location itself. */
val LocationLogEntity.isOwn: Boolean
    get() = source == null
