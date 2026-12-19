package com.ridepilot.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.domain.model.WorkingCategory
import com.ridepilot.app.ui.theme.LocalRidePilotColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PurplePinkMoneyHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "money_header")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "money_drift"
    )

    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF4C1D95),
            Color(0xFF7E22CE),
            Color(0xFFDB2777),
            Color(0xFFF472B6)
        ),
        start = Offset(0f, 0f),
        end = Offset(950f, 200f)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
    ) {
        // Subtle animated Money Note silhouettes in the banner background
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val shiftX = (drift - 0.5f) * w * 0.10f

            fun drawBanknote(centerX: Float, centerY: Float, angleDeg: Float, alpha: Float) {
                val noteW = 74.dp.toPx()
                val noteH = 40.dp.toPx()
                val topLeft = Offset(centerX - noteW / 2f, centerY - noteH / 2f)
                rotate(degrees = angleDeg, pivot = Offset(centerX, centerY)) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = alpha),
                        topLeft = topLeft,
                        size = Size(noteW, noteH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFFDF2F8).copy(alpha = alpha * 1.4f),
                        topLeft = Offset(topLeft.x + 5.dp.toPx(), topLeft.y + 5.dp.toPx()),
                        size = Size(noteW - 10.dp.toPx(), noteH - 10.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 1.5f),
                        radius = 7.dp.toPx(),
                        center = Offset(centerX, centerY)
                    )
                }
            }

            drawBanknote(centerX = w * 0.72f + shiftX, centerY = h * 0.42f, angleDeg = -14f, alpha = 0.16f)
            drawBanknote(centerX = w * 0.88f - shiftX * 0.7f, centerY = h * 0.66f, angleDeg = 12f, alpha = 0.18f)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Payments,
                    contentDescription = null,
                    tint = Color(0xFFFDF2F8),
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 2
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun SectionHeading(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
    )
}

@Composable
fun RidePilotCard(
    modifier: Modifier = Modifier,
    cornerRadiusDp: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalRidePilotColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadiusDp.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, ext.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(content = content)
    }
}

@Composable
fun DashboardMetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val ext = LocalRidePilotColors.current
    RidePilotCard(modifier = modifier, cornerRadiusDp = 18) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlatformPill(
    platform: SupportedPlatform,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlatformLogo(platform = platform, size = 28.dp)
        Text(
            text = platform.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Clean, compact sliding toggle: emerald green when ON, neutral grey when OFF.
 */
@Composable
fun CompactSlideToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabledColor: Color = LocalRidePilotColors.current.onlineGreen,
    disabledColor: Color = Color(0xFFCBD5E1)
) {
    val trackColor = if (checked) enabledColor else disabledColor
    Box(
        modifier = modifier
            .width(40.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Small status slide indicator: green when activated, red when not activated.
 */
@Composable
fun ActivationSlideBadge(
    isActivated: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    val trackColor = if (isActivated) ext.onlineGreen else ext.dangerRed
    Box(
        modifier = modifier
            .width(34.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .padding(2.dp),
        contentAlignment = if (isActivated) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

object FormatUtils {
    fun formatRupees(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            amount.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.0f", amount)
        }
    }

    fun formatDistance(km: Double): String {
        return if (km == 0.0) {
            "0 km"
        } else if (km % 1.0 == 0.0) {
            "${km.toInt()} km"
        } else {
            String.format(Locale.US, "%.1f km", km)
        }
    }

    fun formatHoursFromMinutes(minutes: Int): String {
        if (minutes <= 0) return "0 hrs"
        val hrs = minutes / 60.0
        return if (minutes < 60) {
            "$minutes m"
        } else {
            String.format(Locale.US, "%.1f hrs", hrs)
        }
    }

    fun formatTime(millis: Long): String {
        val formatter = SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault())
        return formatter.format(Date(millis))
    }
}

@Composable
fun workingCategoryLabel(category: WorkingCategory): String {
    return when (category) {
        WorkingCategory.CAB -> appString(R.string.cat_cab)
        WorkingCategory.AUTO -> appString(R.string.cat_auto)
        WorkingCategory.BIKE_TAXI -> appString(R.string.cat_bike_taxi)
        WorkingCategory.FOOD_DELIVERY -> appString(R.string.cat_food)
        WorkingCategory.GROCERY_DELIVERY -> appString(R.string.cat_grocery)
        WorkingCategory.PARCEL_LOGISTICS -> appString(R.string.cat_parcel)
    }
}
