package com.ridepilot.app.data.repository

import android.content.ContentValues
import android.database.Cursor
import com.ridepilot.app.data.local.RidePilotDatabaseHelper
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_CREATED_AT
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_DISTANCE_KM
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_DROP_AREA
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_DURATION_MINUTES
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_FARE_RUPEES
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_ID
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_NOTES
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_PICKUP_AREA
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_PICKUP_DISTANCE_KM
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_PLATFORM
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_REMOTE_ID
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_SERVICE_CATEGORY
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_SHIFT_END
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_SHIFT_START
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_SOURCE
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_STATUS
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_SYNC_STATUS
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.COL_VERIFIED_CAPTURE
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.TABLE_RIDES
import com.ridepilot.app.data.local.RidePilotDatabaseHelper.Companion.TABLE_SHIFTS
import com.ridepilot.app.data.remote.PostgresSyncGateway
import com.ridepilot.app.data.remote.SyncResult
import com.ridepilot.app.domain.model.DailyChartPoint
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.EarningsSummary
import com.ridepilot.app.domain.model.OfferEvaluation
import com.ridepilot.app.domain.model.PlatformBreakdown
import com.ridepilot.app.domain.model.RideRecord
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.RideStatus
import com.ridepilot.app.domain.model.ServiceCategory
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.domain.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class RideRepository(
    private val dbHelper: RidePilotDatabaseHelper,
    private val syncGateway: PostgresSyncGateway? = null
) {

    private val _rides = MutableStateFlow<List<RideRecord>>(emptyList())
    val rides: StateFlow<List<RideRecord>> = _rides.asStateFlow()

    private val _todaySummary = MutableStateFlow(EarningsSummary())
    val todaySummary: StateFlow<EarningsSummary> = _todaySummary.asStateFlow()

    private val _latestOfferEvaluation = MutableStateFlow<OfferEvaluation?>(null)
    val latestOfferEvaluation: StateFlow<OfferEvaluation?> = _latestOfferEvaluation.asStateFlow()

    private val lock = Any()

    init {
        refreshAllSync()
    }

    fun publishOfferEvaluation(evaluation: OfferEvaluation) {
        _latestOfferEvaluation.value = evaluation
    }

    suspend fun insertCapturedRide(record: RideRecord): Long = withContext(Dispatchers.IO) {
        val insertedId = synchronized(lock) {
            val values = ContentValues().apply {
                put(COL_PLATFORM, record.platform.name)
                put(COL_SERVICE_CATEGORY, record.serviceCategory.name)
                put(COL_FARE_RUPEES, record.fareRupees)
                put(COL_DISTANCE_KM, record.distanceKm)
                put(COL_PICKUP_DISTANCE_KM, record.pickupDistanceKm)
                put(COL_DURATION_MINUTES, record.durationMinutes)
                put(COL_STATUS, record.status.name)
                put(COL_PICKUP_AREA, record.pickupArea)
                put(COL_DROP_AREA, record.dropArea)
                put(COL_NOTES, record.notes)
                put(COL_SOURCE, record.source.name)
                put(COL_VERIFIED_CAPTURE, if (record.verifiedCapture) 1 else 0)
                put(COL_CREATED_AT, record.createdAtMillis)
            }
            dbHelper.writableDatabase.insert(TABLE_RIDES, null, values)
        }
        refreshAllSync()
        insertedId
    }

    /**
     * Inserts an auto-detected ride/order unless a matching offer from the same platform
     * and nearly identical fare was already logged in the last 45 seconds.
     */
    fun insertDetectedOfferIfNotDuplicate(
        platform: SupportedPlatform,
        fareRupees: Double,
        distanceKm: Double,
        pickupDistanceKm: Double,
        durationMinutes: Int,
        status: RideStatus,
        source: RideSource,
        notes: String,
        pickupArea: String = "",
        dropArea: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        synchronized(lock) {
            val windowStart = nowMillis - DEDUP_WINDOW_MILLIS
            val cursor = dbHelper.readableDatabase.query(
                TABLE_RIDES,
                arrayOf(COL_ID, COL_FARE_RUPEES),
                "$COL_PLATFORM = ? AND $COL_CREATED_AT >= ?",
                arrayOf(platform.name, windowStart.toString()),
                null,
                null,
                "$COL_CREATED_AT DESC",
                "5"
            )
            var isDuplicate = false
            cursor.use {
                while (it.moveToNext()) {
                    val existingFare = it.getDouble(it.getColumnIndexOrThrow(COL_FARE_RUPEES))
                    if (abs(existingFare - fareRupees) < 1.0) {
                        isDuplicate = true
                        break
                    }
                }
            }
            if (isDuplicate) return null

            val values = ContentValues().apply {
                put(COL_PLATFORM, platform.name)
                put(COL_SERVICE_CATEGORY, platform.defaultCategory.name)
                put(COL_FARE_RUPEES, fareRupees)
                put(COL_DISTANCE_KM, distanceKm)
                put(COL_PICKUP_DISTANCE_KM, pickupDistanceKm)
                put(COL_DURATION_MINUTES, durationMinutes)
                put(COL_STATUS, status.name)
                put(COL_PICKUP_AREA, pickupArea)
                put(COL_DROP_AREA, dropArea)
                put(COL_NOTES, notes)
                put(COL_SOURCE, source.name)
                put(COL_VERIFIED_CAPTURE, if (source != RideSource.SIMULATOR) 1 else 0)
                put(COL_CREATED_AT, nowMillis)
            }
            val id = dbHelper.writableDatabase.insert(TABLE_RIDES, null, values)
            refreshAllSync()
            return id
        }
    }

    suspend fun updateRideStatus(
        rideId: Long,
        newStatus: RideStatus,
        notes: String? = null
    ) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val values = ContentValues().apply {
                put(COL_STATUS, newStatus.name)
                if (notes != null) put(COL_NOTES, notes)
                put(COL_SYNC_STATUS, SyncStatus.PENDING.name)
            }
            dbHelper.writableDatabase.update(
                TABLE_RIDES,
                values,
                "$COL_ID = ?",
                arrayOf(rideId.toString())
            )
        }
        refreshAllSync()
    }

    suspend fun promoteRecentUnknownOffer(
        platform: SupportedPlatform,
        fareRupees: Double,
        newStatus: RideStatus,
        notes: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? = withContext(Dispatchers.IO) {
        val targetId: Long? = synchronized(lock) {
            val windowStart = nowMillis - DEDUP_WINDOW_MILLIS
            val cursor = dbHelper.readableDatabase.query(
                TABLE_RIDES,
                arrayOf(COL_ID, COL_FARE_RUPEES, COL_STATUS),
                "$COL_PLATFORM = ? AND $COL_CREATED_AT >= ?",
                arrayOf(platform.name, windowStart.toString()),
                null,
                null,
                "$COL_CREATED_AT DESC",
                "5"
            )
            var foundId: Long? = null
            cursor.use {
                while (it.moveToNext()) {
                    val existingFare = it.getDouble(it.getColumnIndexOrThrow(COL_FARE_RUPEES))
                    val existingStatus = it.getString(it.getColumnIndexOrThrow(COL_STATUS))
                    if (abs(existingFare - fareRupees) < 1.0 && existingStatus == RideStatus.UNKNOWN.name) {
                        foundId = it.getLong(it.getColumnIndexOrThrow(COL_ID))
                        break
                    }
                }
            }
            if (foundId != null) {
                val values = ContentValues().apply {
                    put(COL_STATUS, newStatus.name)
                    put(COL_NOTES, notes)
                    put(COL_SYNC_STATUS, SyncStatus.PENDING.name)
                }
                dbHelper.writableDatabase.update(
                    TABLE_RIDES,
                    values,
                    "$COL_ID = ?",
                    arrayOf(foundId.toString())
                )
            }
            foundId
        }
        if (targetId != null) {
            refreshAllSync()
        }
        targetId
    }

    fun startShiftSession(nowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            closeOpenShiftsInternal(nowMillis)
            val values = ContentValues().apply {
                put(COL_SHIFT_START, nowMillis)
                putNull(COL_SHIFT_END)
            }
            dbHelper.writableDatabase.insert(TABLE_SHIFTS, null, values)
            refreshAllSync()
        }
    }

    fun endShiftSession(nowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            closeOpenShiftsInternal(nowMillis)
            refreshAllSync()
        }
    }

    fun computeSummaryForDays(days: Int, nowMillis: Long = System.currentTimeMillis()): EarningsSummary {
        val rangeStart = if (days <= 1) startOfDayMillis(nowMillis) else startOfDaysAgoMillis(days - 1, nowMillis)
        val filteredRides = _rides.value.filter { it.createdAtMillis >= rangeStart }

        val earningRides = filteredRides.filter {
            it.status == RideStatus.COMPLETED || it.status == RideStatus.ACCEPTED
        }
        val completedCount = filteredRides.count { it.status == RideStatus.COMPLETED }
        val cancelledOrSkipped = filteredRides.count {
            it.status == RideStatus.CANCELLED ||
                it.status == RideStatus.REJECTED_BY_FILTER ||
                it.status == RideStatus.EXPIRED
        }

        val shiftMinutes = if (days <= 1) {
            computeTodayActiveMinutesInternal(nowMillis)
        } else {
            earningRides.sumOf { it.durationMinutes }
        }

        return EarningsSummary(
            grossEarnings = earningRides.sumOf { it.fareRupees },
            acceptedRides = earningRides.size,
            completedRides = completedCount,
            cancelledOrSkippedRides = cancelledOrSkipped,
            totalDistanceKm = earningRides.sumOf { it.distanceKm },
            activeMinutes = shiftMinutes
        )
    }

    fun computePlatformBreakdown(days: Int, nowMillis: Long = System.currentTimeMillis()): List<PlatformBreakdown> {
        val rangeStart = if (days <= 1) startOfDayMillis(nowMillis) else startOfDaysAgoMillis(days - 1, nowMillis)
        val earningRides = _rides.value.filter {
            it.createdAtMillis >= rangeStart &&
                (it.status == RideStatus.COMPLETED || it.status == RideStatus.ACCEPTED)
        }
        return earningRides.groupBy { it.platform }
            .map { (platform, list) ->
                PlatformBreakdown(
                    platform = platform,
                    rideCount = list.size,
                    grossEarnings = list.sumOf { it.fareRupees },
                    totalDistanceKm = list.sumOf { it.distanceKm }
                )
            }
            .sortedByDescending { it.grossEarnings }
    }

    fun computeDailyChartPoints(days: Int, nowMillis: Long = System.currentTimeMillis()): List<DailyChartPoint> {
        val bucketCount = days.coerceIn(1, 7)
        val labelFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
        val earningRides = _rides.value.filter {
            it.status == RideStatus.COMPLETED || it.status == RideStatus.ACCEPTED
        }

        return (bucketCount - 1 downTo 0).map { offset ->
            val dayStart = startOfDaysAgoMillis(offset, nowMillis)
            val dayEnd = dayStart + 86_400_000L
            val total = earningRides
                .filter { it.createdAtMillis in dayStart until dayEnd }
                .sumOf { it.fareRupees }
            DailyChartPoint(
                label = labelFormat.format(Date(dayStart)),
                earnings = total
            )
        }
    }

    fun lastActivityByPlatform(): Map<SupportedPlatform, Long> {
        return _rides.value
            .groupBy { it.platform }
            .mapValues { (_, list) -> list.maxOf { it.createdAtMillis } }
    }

    suspend fun syncPendingToPostgres(
        endpointUrl: String,
        driver: DriverPreferences,
        bearerToken: String? = null
    ): SyncResult {
        val gateway = syncGateway ?: return SyncResult(emptyList(), "Sync gateway unavailable")
        val pendingRides = _rides.value.filter { it.syncStatus != SyncStatus.SYNCED }
        if (pendingRides.isEmpty()) {
            return SyncResult(emptyList(), null)
        }
        val result = gateway.pushPending(endpointUrl, bearerToken, driver, pendingRides)
        if (result.errorMessage == null) {
            withContext(Dispatchers.IO) {
                synchronized(lock) {
                    val syncedValues = ContentValues().apply {
                        put(COL_SYNC_STATUS, SyncStatus.SYNCED.name)
                    }
                    result.syncedRideIds.forEach { id ->
                        dbHelper.writableDatabase.update(
                            TABLE_RIDES,
                            syncedValues,
                            "$COL_ID = ?",
                            arrayOf(id.toString())
                        )
                    }
                }
                refreshAllSync()
            }
        }
        return result
    }

    private fun closeOpenShiftsInternal(nowMillis: Long) {
        val values = ContentValues().apply {
            put(COL_SHIFT_END, nowMillis)
        }
        dbHelper.writableDatabase.update(
            TABLE_SHIFTS,
            values,
            "$COL_SHIFT_END IS NULL",
            null
        )
    }

    private fun refreshAllSync() {
        synchronized(lock) {
            _rides.value = queryAllRidesInternal()
            _todaySummary.value = computeSummaryFromLists(_rides.value, System.currentTimeMillis())
        }
    }

    private fun computeSummaryFromLists(
        rides: List<RideRecord>,
        nowMillis: Long
    ): EarningsSummary {
        val todayStart = startOfDayMillis(nowMillis)
        val todayRides = rides.filter { it.createdAtMillis >= todayStart }
        val earningRides = todayRides.filter {
            it.status == RideStatus.COMPLETED || it.status == RideStatus.ACCEPTED
        }
        val completedCount = todayRides.count { it.status == RideStatus.COMPLETED }
        val cancelledOrSkipped = todayRides.count {
            it.status == RideStatus.CANCELLED ||
                it.status == RideStatus.REJECTED_BY_FILTER ||
                it.status == RideStatus.EXPIRED
        }
        val shiftMinutes = computeTodayActiveMinutesInternal(nowMillis)
        return EarningsSummary(
            grossEarnings = earningRides.sumOf { it.fareRupees },
            acceptedRides = earningRides.size,
            completedRides = completedCount,
            cancelledOrSkippedRides = cancelledOrSkipped,
            totalDistanceKm = earningRides.sumOf { it.distanceKm },
            activeMinutes = shiftMinutes
        )
    }

    private fun computeTodayActiveMinutesInternal(nowMillis: Long): Int {
        val todayStart = startOfDayMillis(nowMillis)
        var totalMillis = 0L
        val cursor = dbHelper.readableDatabase.query(
            TABLE_SHIFTS,
            arrayOf(COL_SHIFT_START, COL_SHIFT_END),
            "$COL_SHIFT_START >= ? OR $COL_SHIFT_END IS NULL OR $COL_SHIFT_END >= ?",
            arrayOf(todayStart.toString(), todayStart.toString()),
            null,
            null,
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                val start = maxOf(it.getLong(it.getColumnIndexOrThrow(COL_SHIFT_START)), todayStart)
                val endIdx = it.getColumnIndexOrThrow(COL_SHIFT_END)
                val end = if (it.isNull(endIdx)) nowMillis else it.getLong(endIdx)
                if (end > start) {
                    totalMillis += (end - start)
                }
            }
        }
        return (totalMillis / 60_000L).toInt()
    }

    private fun queryAllRidesInternal(): List<RideRecord> {
        val list = mutableListOf<RideRecord>()
        val cursor = dbHelper.readableDatabase.query(
            TABLE_RIDES,
            null,
            null,
            null,
            null,
            null,
            "$COL_CREATED_AT DESC",
            "500"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(readRideFromCursor(it))
            }
        }
        return list
    }

    private fun readRideFromCursor(cursor: Cursor): RideRecord {
        val platformName = cursor.getString(cursor.getColumnIndexOrThrow(COL_PLATFORM))
        val platform = runCatching { SupportedPlatform.valueOf(platformName) }
            .getOrDefault(SupportedPlatform.OTHER)
        val catName = cursor.getString(cursor.getColumnIndexOrThrow(COL_SERVICE_CATEGORY))
        val category = runCatching { ServiceCategory.valueOf(catName) }
            .getOrDefault(platform.defaultCategory)
        val statusName = cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS))
        val status = runCatching { RideStatus.valueOf(statusName) }
            .getOrDefault(RideStatus.ACCEPTED)
        val sourceName = cursor.getString(cursor.getColumnIndexOrThrow(COL_SOURCE))
        val source = runCatching { RideSource.valueOf(sourceName) }
            .getOrDefault(RideSource.ACCESSIBILITY)
        val syncName = cursor.getString(cursor.getColumnIndexOrThrow(COL_SYNC_STATUS))
        val syncStatus = runCatching { SyncStatus.valueOf(syncName) }
            .getOrDefault(SyncStatus.PENDING)
        val remoteIdIdx = cursor.getColumnIndexOrThrow(COL_REMOTE_ID)
        val remoteId = if (cursor.isNull(remoteIdIdx)) null else cursor.getString(remoteIdIdx)
        val verifiedIdx = cursor.getColumnIndex(COL_VERIFIED_CAPTURE)
        val verifiedCapture = if (verifiedIdx >= 0) cursor.getInt(verifiedIdx) == 1 else true

        return RideRecord(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
            platform = platform,
            serviceCategory = category,
            fareRupees = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_FARE_RUPEES)),
            distanceKm = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_DISTANCE_KM)),
            pickupDistanceKm = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_PICKUP_DISTANCE_KM)),
            durationMinutes = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DURATION_MINUTES)),
            status = status,
            pickupArea = cursor.getString(cursor.getColumnIndexOrThrow(COL_PICKUP_AREA)),
            dropArea = cursor.getString(cursor.getColumnIndexOrThrow(COL_DROP_AREA)),
            notes = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOTES)),
            source = source,
            verifiedCapture = verifiedCapture,
            createdAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)),
            remoteId = remoteId,
            syncStatus = syncStatus
        )
    }

    private fun startOfDayMillis(nowMillis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun startOfDaysAgoMillis(daysAgo: Int, nowMillis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    companion object {
        private const val DEDUP_WINDOW_MILLIS = 45_000L
    }
}
