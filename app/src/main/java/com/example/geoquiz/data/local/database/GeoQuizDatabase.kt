package com.example.geoquiz.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MessageEntity::class,
        LocationLogEntity::class,
        RiderEntity::class,
        ContactKeyEntity::class,
        PlaceEntity::class,
        FingerprintEntity::class,
    ],
    version = 4,
    exportSchema = true, // Written to app/schemas/ (see ksp { } in app/build.gradle.kts).
)
abstract class GeoQuizDatabase : RoomDatabase() {

    abstract fun messageDao(): MessageDao
    abstract fun locationLogDao(): LocationLogDao
    abstract fun riderDao(): RiderDao
    abstract fun contactKeyDao(): ContactKeyDao
    abstract fun placeDao(): PlaceDao
    abstract fun fingerprintDao(): FingerprintDao

    companion object {
        const val NAME = "GeoQuizDatabase.db"

        /** Creates the version 2 tables on databases made by version 1 of the app. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Location_logs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`latitude` REAL NOT NULL, " +
                        "`longitude` REAL NOT NULL, " +
                        "`accuracy` REAL NOT NULL, " +
                        "`signal_dbm` INTEGER NOT NULL, " +
                        "`timing_advance` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Messages` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sender` TEXT NOT NULL, " +
                        "`message` TEXT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`receiver` TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Riders` (" +
                        "`phone_number` TEXT NOT NULL PRIMARY KEY, " +
                        "`name` TEXT, " +
                        "`is_available` INTEGER NOT NULL)"
                )
            }
        }

        /** Version 3: remembers who sent each location and which provider measured it. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `Location_logs` ADD COLUMN `source` TEXT")
                db.execSQL("ALTER TABLE `Location_logs` ADD COLUMN `provider` TEXT")
            }
        }

        /** Version 4: encrypted-message flag, contact keys, local places and signal fingerprints. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `Messages` ADD COLUMN `is_encrypted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Contact_keys` (" +
                        "`phone_key` TEXT NOT NULL, " +
                        "`phone` TEXT NOT NULL, " +
                        "`public_key` TEXT NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "`verified` INTEGER NOT NULL, " +
                        "`key_changed` INTEGER NOT NULL, " +
                        "`peer_has_my_key` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`phone_key`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Places` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`latitude` REAL NOT NULL, " +
                        "`longitude` REAL NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`shared_by` TEXT)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `Fingerprints` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`latitude` REAL NOT NULL, " +
                        "`longitude` REAL NOT NULL, " +
                        "`accuracy` REAL NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`place_id` INTEGER, " +
                        "`cells` TEXT NOT NULL, " +
                        "`wifi` TEXT NOT NULL)"
                )
            }
        }
    }
}
