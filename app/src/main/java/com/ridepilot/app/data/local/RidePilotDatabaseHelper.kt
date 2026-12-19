package com.ridepilot.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local offline-first SQLite cache and sync queue for RidePilot rides and shift sessions.
 */
class RidePilotDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_RIDES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PLATFORM TEXT NOT NULL,
                $COL_SERVICE_CATEGORY TEXT NOT NULL,
                $COL_FARE_RUPEES REAL NOT NULL,
                $COL_DISTANCE_KM REAL NOT NULL,
                $COL_PICKUP_DISTANCE_KM REAL NOT NULL DEFAULT 0.0,
                $COL_DURATION_MINUTES INTEGER NOT NULL DEFAULT 0,
                $COL_STATUS TEXT NOT NULL,
                $COL_PICKUP_AREA TEXT NOT NULL DEFAULT '',
                $COL_DROP_AREA TEXT NOT NULL DEFAULT '',
                $COL_NOTES TEXT NOT NULL DEFAULT '',
                $COL_SOURCE TEXT NOT NULL,
                $COL_VERIFIED_CAPTURE INTEGER NOT NULL DEFAULT 1,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_REMOTE_ID TEXT,
                $COL_SYNC_STATUS TEXT NOT NULL DEFAULT 'PENDING'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX idx_rides_created_at ON $TABLE_RIDES ($COL_CREATED_AT)
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_SHIFTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SHIFT_START INTEGER NOT NULL,
                $COL_SHIFT_END INTEGER
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_RIDES ADD COLUMN $COL_VERIFIED_CAPTURE INTEGER NOT NULL DEFAULT 1"
                )
            }
        }
    }

    companion object {
        const val DATABASE_NAME = "ridepilot.db"
        const val DATABASE_VERSION = 2

        const val TABLE_RIDES = "rides"
        const val TABLE_SHIFTS = "shift_sessions"

        const val COL_ID = "id"
        const val COL_PLATFORM = "platform"
        const val COL_SERVICE_CATEGORY = "service_category"
        const val COL_FARE_RUPEES = "fare_rupees"
        const val COL_DISTANCE_KM = "distance_km"
        const val COL_PICKUP_DISTANCE_KM = "pickup_distance_km"
        const val COL_DURATION_MINUTES = "duration_minutes"
        const val COL_STATUS = "status"
        const val COL_PICKUP_AREA = "pickup_area"
        const val COL_DROP_AREA = "drop_area"
        const val COL_NOTES = "notes"
        const val COL_SOURCE = "source"
        const val COL_VERIFIED_CAPTURE = "verified_capture"
        const val COL_CREATED_AT = "created_at_millis"
        const val COL_REMOTE_ID = "remote_id"
        const val COL_SYNC_STATUS = "sync_status"

        const val COL_SHIFT_START = "started_at_millis"
        const val COL_SHIFT_END = "ended_at_millis"
    }
}
