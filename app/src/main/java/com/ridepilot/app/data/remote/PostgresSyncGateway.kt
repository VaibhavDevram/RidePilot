package com.ridepilot.app.data.remote

import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.RideRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SyncResult(
    val syncedRideIds: List<Long>,
    val errorMessage: String? = null
)

/**
 * Backend API client for PostgreSQL persistence (NestJS / REST API backed by PostgreSQL + Prisma).
 * No database credentials or secret keys are stored inside the Android APK.
 */
interface PostgresSyncGateway {
    suspend fun pushPending(
        endpointUrl: String,
        bearerToken: String?,
        driver: DriverPreferences,
        rides: List<RideRecord>
    ): SyncResult
}

class HttpPostgresSyncGateway : PostgresSyncGateway {

    override suspend fun pushPending(
        endpointUrl: String,
        bearerToken: String?,
        driver: DriverPreferences,
        rides: List<RideRecord>
    ): SyncResult = withContext(Dispatchers.IO) {
        val cleanUrl = endpointUrl.trim().trimEnd('/')
        if (cleanUrl.isEmpty()) {
            return@withContext SyncResult(
                syncedRideIds = emptyList(),
                errorMessage = "Backend API URL not configured"
            )
        }
        if (!cleanUrl.startsWith("https://") &&
            !cleanUrl.startsWith("http://127.0.0.1") &&
            !cleanUrl.startsWith("http://10.0.2.2") &&
            !cleanUrl.startsWith("http://192.168.")
        ) {
            return@withContext SyncResult(
                syncedRideIds = emptyList(),
                errorMessage = "HTTPS endpoint required for production sync"
            )
        }

        runCatching {
            val payload = JSONObject().apply {
                put("rides", JSONArray().apply {
                    rides.forEach { ride ->
                        put(
                            JSONObject().apply {
                                put("local_id", ride.id)
                                put("platform", ride.platform.name)
                                put("service_category", ride.serviceCategory.name)
                                put("fare_rupees", ride.fareRupees)
                                put("distance_km", ride.distanceKm)
                                put("pickup_distance_km", ride.pickupDistanceKm)
                                put("duration_minutes", ride.durationMinutes)
                                put("status", ride.status.name)
                                put("pickup_area", ride.pickupArea)
                                put("drop_area", ride.dropArea)
                                put("notes", ride.notes)
                                put("source", ride.source.name)
                                put("verified_capture", ride.verifiedCapture)
                                put("created_at_millis", ride.createdAtMillis)
                            }
                        )
                    }
                })
            }

            val connection = (URL("$cleanUrl/v1/sync/batch").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = connection.responseCode
            if (code in 200..299) {
                connection.inputStream.bufferedReader().use(BufferedReader::readText)
                SyncResult(syncedRideIds = rides.map { it.id })
            } else {
                SyncResult(
                    syncedRideIds = emptyList(),
                    errorMessage = "Sync failed with HTTP $code"
                )
            }
        }.getOrElse { error ->
            SyncResult(
                syncedRideIds = emptyList(),
                errorMessage = error.message ?: "Network error during PostgreSQL sync"
            )
        }
    }
}
