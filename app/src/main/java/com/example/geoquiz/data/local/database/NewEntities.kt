package com.example.geoquiz.data.local.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Another phone's public key for encrypted locations (database version 4).
 * One row per contact, keyed by [com.example.geoquiz.util.phoneKey].
 */
@Entity(tableName = "Contact_keys")
data class ContactKeyEntity(
    @PrimaryKey
    @ColumnInfo(name = "phone_key")
    val phoneKey: String,

    /** The number as last seen, for display. */
    @ColumnInfo(name = "phone")
    val phone: String,

    /** X25519 public key, URL-safe Base64 (43 characters). */
    @ColumnInfo(name = "public_key")
    val publicKey: String,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,

    /** True after both people compared safety codes in person. */
    @ColumnInfo(name = "verified")
    val verified: Boolean = false,

    /** True when this contact's key replaced an earlier one and hasn't been verified since. */
    @ColumnInfo(name = "key_changed")
    val keyChanged: Boolean = false,

    /** True once this contact sent something encrypted with our key, so they clearly have it. */
    @ColumnInfo(name = "peer_has_my_key")
    val peerHasMyKey: Boolean = false,
)

/** A named spot on this phone's own local map: a stage, landmark, estate… (database version 4). */
@Entity(tableName = "Places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Int = 0,

    @ColumnInfo(name = "name")
    val name: String,

    /** A [com.example.geoquiz.util.PlaceKind] code. */
    @ColumnInfo(name = "kind")
    val kind: String,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    @ColumnInfo(name = "note")
    val note: String = "",

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    /** Phone number the place came from by SMS, or null if made on this phone. */
    @ColumnInfo(name = "shared_by")
    val sharedBy: String? = null,
)

/**
 * The radio signals heard at a known point (database version 4), used by the positioning lab
 * to estimate position later from signals alone.
 *
 * [cells] and [wifi] use the compact text forms of [com.example.geoquiz.lab.SignalCodec].
 */
@Entity(tableName = "Fingerprints")
data class FingerprintEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Int = 0,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    /** How sure the recorded position is, in metres. */
    @ColumnInfo(name = "accuracy")
    val accuracy: Float,

    @ColumnInfo(name = "label")
    val label: String,

    @ColumnInfo(name = "place_id")
    val placeId: Int? = null,

    @ColumnInfo(name = "cells")
    val cells: String,

    @ColumnInfo(name = "wifi")
    val wifi: String,
)
