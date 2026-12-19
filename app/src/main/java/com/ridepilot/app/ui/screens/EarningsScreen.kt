package com.ridepilot.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.DailyChartPoint
import com.ridepilot.app.domain.model.EarningsSummary
import com.ridepilot.app.domain.model.PlatformBreakdown
import com.ridepilot.app.domain.model.RideRecord
import com.ridepilot.app.ui.components.DashboardMetricCard
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.PlatformPill
import com.ridepilot.app.ui.components.PurplePinkMoneyHeader
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors
import com.ridepilot.app.ui.viewmodel.EarningsRange

@Composable
fun EarningsScreen(
    rides: List<RideRecord>,
    summaryProvider: (EarningsRange) -> EarningsSummary,
    breakdownProvider: (EarningsRange) -> List<PlatformBreakdown>,
    chartProvider: (EarningsRange) -> List<DailyChartPoint>,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    var selectedRange by remember { mutableStateOf(EarningsRange.TODAY) }

    val summary = remember(rides, selectedRange) { summaryProvider(selectedRange) }
    val breakdown = remember(rides, selectedRange) { breakdownProvider(selectedRange) }
    val chartPoints = remember(rides, selectedRange) { chartProvider(selectedRange) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        PurplePinkMoneyHeader(
            title = appString(R.string.earnings_analytics_title),
            subtitle = "₹${FormatUtils.formatRupees(summary.grossEarnings)} • ${summary.acceptedRides} ${appString(R.string.accepted_rides_label)}"
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedRange == EarningsRange.TODAY,
                onClick = { selectedRange = EarningsRange.TODAY },
                label = { Text(appString(R.string.range_today)) }
            )
            FilterChip(
                selected = selectedRange == EarningsRange.WEEK,
                onClick = { selectedRange = EarningsRange.WEEK },
                label = { Text(appString(R.string.range_7_days)) }
            )
            FilterChip(
                selected = selectedRange == EarningsRange.MONTH,
                onClick = { selectedRange = EarningsRange.MONTH },
                label = { Text(appString(R.string.range_30_days)) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            DashboardMetricCard(
                title = appString(R.string.gross_earnings),
                value = "₹${FormatUtils.formatRupees(summary.grossEarnings)}",
                accentColor = ext.onlineGreen,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            DashboardMetricCard(
                title = appString(R.string.accepted_rides_label),
                value = summary.acceptedRides.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            DashboardMetricCard(
                title = appString(R.string.avg_per_ride),
                value = "₹${FormatUtils.formatRupees(summary.averageEarningPerRide)}",
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            DashboardMetricCard(
                title = appString(R.string.total_distance_label),
                value = FormatUtils.formatDistance(summary.totalDistanceKm),
                modifier = Modifier.weight(1f)
            )
        }

        if (chartPoints.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            SectionHeading(text = appString(R.string.earnings_chart_title))
            Spacer(modifier = Modifier.height(12.dp))
            EarningsBarChart(points = chartPoints)
        }

        Spacer(modifier = Modifier.height(24.dp))
        SectionHeading(text = appString(R.string.platform_breakdown))
        Spacer(modifier = Modifier.height(12.dp))

        if (breakdown.isEmpty()) {
            RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = appString(R.string.no_rides_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.mutedText,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val maxGross = breakdown.maxOf { it.grossEarnings }.coerceAtLeast(1.0)
            RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    breakdown.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlatformPill(platform = item.platform)
                                Text(
                                    text = "₹${FormatUtils.formatRupees(item.grossEarnings)} (${item.rideCount})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (item.grossEarnings / maxGross).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = ext.onlineGreen
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun EarningsBarChart(points: List<DailyChartPoint>) {
    val ext = LocalRidePilotColors.current
    val maxVal = points.maxOfOrNull { it.earnings }?.coerceAtLeast(1.0) ?: 1.0

    RidePilotCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                val count = points.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.48f).coerceAtMost(36.dp.toPx())
                points.forEachIndexed { index, point ->
                    val ratio = (point.earnings / maxVal).toFloat().coerceIn(0f, 1f)
                    val barHeight = (size.height * ratio).coerceAtLeast(
                        if (point.earnings > 0) 8.dp.toPx() else 3.dp.toPx()
                    )
                    val left = index * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight
                    drawRoundRect(
                        color = if (point.earnings > 0) ext.onlineGreen else ext.cardBorder,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                points.forEach { point ->
                    Text(
                        text = point.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )
                }
            }
        }
    }
}
