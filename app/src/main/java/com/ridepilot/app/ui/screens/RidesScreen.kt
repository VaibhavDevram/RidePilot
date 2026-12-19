package com.ridepilot.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.RideRecord
import com.ridepilot.app.domain.model.RideStatus
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.PlatformPill
import com.ridepilot.app.ui.components.PurplePinkMoneyHeader
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.theme.LocalRidePilotColors
import com.ridepilot.app.ui.viewmodel.RideFilterChip

@Composable
fun RidesScreen(
    rides: List<RideRecord>,
    onUpdateStatus: (Long, RideStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    var activeFilter by remember { mutableStateOf(RideFilterChip.ALL) }
    var selectedPlatform by remember { mutableStateOf<SupportedPlatform?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredRides = remember(rides, activeFilter, selectedPlatform, searchQuery) {
        val q = searchQuery.trim().lowercase()
        rides.filter { ride ->
            val matchesStatus = when (activeFilter) {
                RideFilterChip.ALL -> true
                RideFilterChip.ACCEPTED -> ride.status == RideStatus.ACCEPTED
                RideFilterChip.COMPLETED -> ride.status == RideStatus.COMPLETED
                RideFilterChip.FILTERED -> ride.status == RideStatus.REJECTED_BY_FILTER ||
                    ride.status == RideStatus.CANCELLED ||
                    ride.status == RideStatus.EXPIRED
            }
            val matchesPlatform = selectedPlatform == null || ride.platform == selectedPlatform
            val matchesQuery = q.isEmpty() ||
                ride.platform.displayName.lowercase().contains(q) ||
                ride.notes.lowercase().contains(q) ||
                ride.pickupArea.lowercase().contains(q) ||
                ride.dropArea.lowercase().contains(q)
            matchesStatus && matchesPlatform && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        PurplePinkMoneyHeader(
            title = appString(R.string.rides_history_title),
            subtitle = "${rides.size} ${appString(R.string.verified_rides_stat)}"
        )
        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(appString(R.string.search_history_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Status filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeFilter == RideFilterChip.ALL,
                onClick = { activeFilter = RideFilterChip.ALL },
                label = { Text(appString(R.string.filter_all)) }
            )
            FilterChip(
                selected = activeFilter == RideFilterChip.ACCEPTED,
                onClick = { activeFilter = RideFilterChip.ACCEPTED },
                label = { Text(appString(R.string.filter_accepted)) }
            )
            FilterChip(
                selected = activeFilter == RideFilterChip.COMPLETED,
                onClick = { activeFilter = RideFilterChip.COMPLETED },
                label = { Text(appString(R.string.filter_completed)) }
            )
            FilterChip(
                selected = activeFilter == RideFilterChip.FILTERED,
                onClick = { activeFilter = RideFilterChip.FILTERED },
                label = { Text(appString(R.string.filter_filtered)) }
            )
        }

        // Platform filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedPlatform == null,
                onClick = { selectedPlatform = null },
                label = { Text(appString(R.string.filter_all)) }
            )
            SupportedPlatform.entries.filter { it != SupportedPlatform.OTHER }.forEach { platform ->
                FilterChip(
                    selected = selectedPlatform == platform,
                    onClick = {
                        selectedPlatform = if (selectedPlatform == platform) null else platform
                    },
                    label = { Text(platform.displayName) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredRides.isEmpty()) {
            RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = appString(R.string.no_rides_yet),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ext.mutedText,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredRides, key = { it.id }) { ride ->
                    RideHistoryCard(
                        ride = ride,
                        onMarkCompleted = { onUpdateStatus(ride.id, RideStatus.COMPLETED) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RideHistoryCard(
    ride: RideRecord,
    onMarkCompleted: () -> Unit
) {
    val ext = LocalRidePilotColors.current
    val statusLabel = when (ride.status) {
        RideStatus.COMPLETED -> appString(R.string.status_completed)
        RideStatus.ACCEPTED -> appString(R.string.status_accepted_auto)
        RideStatus.CANCELLED -> appString(R.string.status_cancelled)
        RideStatus.REJECTED_BY_FILTER -> appString(R.string.status_rejected_filter)
        RideStatus.EXPIRED -> appString(R.string.status_expired)
        RideStatus.UNKNOWN -> appString(R.string.status_unknown)
    }
    val statusColor = when (ride.status) {
        RideStatus.COMPLETED, RideStatus.ACCEPTED -> ext.onlineGreen
        RideStatus.CANCELLED, RideStatus.REJECTED_BY_FILTER, RideStatus.EXPIRED -> ext.warningAmber
        RideStatus.UNKNOWN -> ext.mutedText
    }

    RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 16) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlatformPill(platform = ride.platform)
                Text(
                    text = "₹${FormatUtils.formatRupees(ride.fareRupees)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val rateText = if (ride.distanceKm > 0.0) {
                " • ₹${FormatUtils.formatRupees(ride.rupeesPerKm)}/km"
            } else {
                ""
            }
            Text(
                text = "${FormatUtils.formatDistance(ride.distanceKm)}$rateText • $statusLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (ride.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = ride.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.mutedText
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (ride.verifiedCapture) ext.onlineTint else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (ride.verifiedCapture) {
                                appString(R.string.verified_capture_badge)
                            } else {
                                appString(R.string.simulated_badge)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ride.verifiedCapture) ext.onlineGreen else ext.mutedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = FormatUtils.formatTime(ride.createdAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )
                }

                if (ride.status == RideStatus.ACCEPTED) {
                    TextButton(onClick = onMarkCompleted) {
                        Text(appString(R.string.status_completed), color = ext.onlineGreen)
                    }
                }
            }
        }
    }
}
