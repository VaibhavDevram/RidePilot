package com.ridepilot.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.FilterProfilePreset
import com.ridepilot.app.domain.model.FilterRule
import com.ridepilot.app.domain.model.OfferEvaluation
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors

private val maharashtraQuickAreas = listOf(
    "Ambernath",
    "Ulhasnagar",
    "Kalyan",
    "Dombivli",
    "Thane",
    "Badlapur",
    "Pune Station",
    "Hinjewadi",
    "Andheri"
)

private val FilterPurple = Color(0xFF5B21B6)
private val FilterBlue = Color(0xFF1D4ED8)
private val FilterCoral = Color(0xFFEA580C)
private val FilterCharcoal = Color(0xFF111318)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantConfigScreen(
    preferences: DriverPreferences,
    simulatorResult: OfferEvaluation?,
    onApplyFilterProfile: (FilterProfilePreset) -> Unit,
    onSaveConfig: (Boolean, Boolean, Boolean, FilterRule) -> Unit,
    onRunSimulator: (SupportedPlatform, String, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    val strongInk = MaterialTheme.colorScheme.onSurface

    var minFareText by remember(preferences.filterRule.minFareRupees) {
        mutableStateOf(preferences.filterRule.minFareRupees.toInt().toString())
    }
    var minRateText by remember(preferences.filterRule.minRupeesPerKm) {
        mutableStateOf(preferences.filterRule.minRupeesPerKm.toInt().toString())
    }
    var maxPickupText by remember(preferences.filterRule.maxPickupDistanceKm) {
        mutableStateOf(preferences.filterRule.maxPickupDistanceKm.toString())
    }
    var maxTripText by remember(preferences.filterRule.maxTripDistanceKm) {
        mutableStateOf(preferences.filterRule.maxTripDistanceKm.toInt().toString())
    }
    var preferredAreas by remember(preferences.filterRule.preferredAreas) {
        mutableStateOf(preferences.filterRule.preferredAreas)
    }
    var areaInput by remember { mutableStateOf("") }

    var simPlatform by remember { mutableStateOf(SupportedPlatform.UBER) }
    var simText by remember { mutableStateOf("New Uber trip ₹185 • 7.2 km • Pickup 1.1 km • Drop Ambernath East") }

    val inputTextStyle = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = strongInk
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = appString(R.string.back),
                    tint = strongInk
                )
            }
            SectionHeading(text = appString(R.string.assistant_config_title))
        }

        // 1. Filter Modes Card (Zepto Purple Accent)
        ColoredFilterSectionCard(
            title = appString(R.string.filter_profiles_title),
            icon = Icons.Rounded.Speed,
            accentColor = FilterPurple
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterProfilePreset.entries.forEach { preset ->
                    val selected = preferences.activeFilterProfile == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyFilterProfile(preset) },
                        label = {
                            Text(
                                text = filterProfileLabel(preset),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else strongInk
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FilterPurple,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        // 2. Fare & Distance Rules Card (Royal Blue Accent + Large High-Contrast Labels)
        ColoredFilterSectionCard(
            title = appString(R.string.filter_rules_section_title),
            icon = Icons.Rounded.Tune,
            accentColor = FilterBlue
        ) {
            OutlinedTextField(
                value = minFareText,
                onValueChange = { minFareText = it },
                label = {
                    Text(
                        text = appString(R.string.min_fare_label),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strongInk
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.CurrencyRupee, contentDescription = null, tint = Color(0xFFD97706))
                },
                textStyle = inputTextStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = minRateText,
                onValueChange = { minRateText = it },
                label = {
                    Text(
                        text = appString(R.string.min_rate_km_label),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strongInk
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = FilterBlue)
                },
                textStyle = inputTextStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = maxPickupText,
                onValueChange = { maxPickupText = it },
                label = {
                    Text(
                        text = appString(R.string.max_pickup_km_label),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strongInk
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.NearMe, contentDescription = null, tint = ext.onlineGreen)
                },
                textStyle = inputTextStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = maxTripText,
                onValueChange = { maxTripText = it },
                label = {
                    Text(
                        text = appString(R.string.max_trip_km_label),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strongInk
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Route, contentDescription = null, tint = FilterPurple)
                },
                textStyle = inputTextStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 3. Preferred Areas Card (Coral-Orange Accent + Large Dark Readable Text)
        ColoredFilterSectionCard(
            title = appString(R.string.preferred_areas_title),
            icon = Icons.Rounded.AddLocationAlt,
            accentColor = FilterCoral
        ) {
            Text(
                text = appString(R.string.preferred_areas_subtitle),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = strongInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = areaInput,
                    onValueChange = { areaInput = it },
                    label = {
                        Text(
                            text = appString(R.string.preferred_area_hint),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = strongInk
                        )
                    },
                    textStyle = inputTextStyle,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val clean = areaInput.trim()
                        if (clean.isNotEmpty() && preferredAreas.none { it.equals(clean, ignoreCase = true) }) {
                            preferredAreas = preferredAreas + clean
                            areaInput = ""
                        }
                    },
                    enabled = areaInput.trim().isNotEmpty(),
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FilterCoral,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = appString(R.string.add_area_button),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (preferredAreas.isEmpty()) {
                Text(
                    text = appString(R.string.all_areas_active_note),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.onlineGreen
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preferredAreas.forEach { area ->
                        InputChip(
                            selected = true,
                            onClick = { preferredAreas = preferredAreas.filterNot { it == area } },
                            label = {
                                Text(
                                    text = area,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = FilterCoral,
                                selectedLabelColor = Color.White,
                                selectedTrailingIconColor = Color.White
                            ),
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            Text(
                text = appString(R.string.quick_areas_label),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = strongInk
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                maharashtraQuickAreas.forEach { area ->
                    val isAdded = preferredAreas.any { it.equals(area, ignoreCase = true) }
                    FilterChip(
                        selected = isAdded,
                        onClick = {
                            preferredAreas = if (isAdded) {
                                preferredAreas.filterNot { it.equals(area, ignoreCase = true) }
                            } else {
                                preferredAreas + area
                            }
                        },
                        label = {
                            Text(
                                text = area,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isAdded) Color.White else strongInk
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FilterCoral,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val rule = FilterRule(
                        minFareRupees = minFareText.toDoubleOrNull() ?: 45.0,
                        minRupeesPerKm = minRateText.toDoubleOrNull() ?: 12.0,
                        maxPickupDistanceKm = maxPickupText.toDoubleOrNull() ?: 3.5,
                        maxTripDistanceKm = maxTripText.toDoubleOrNull() ?: 25.0,
                        preferredAreas = preferredAreas,
                        alertOnGoodRide = true,
                        autoAssistAccept = true
                    )
                    onSaveConfig(true, true, true, rule)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.onlineGreen,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = appString(R.string.save_rules),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 4. Filter Simulator Card (Charcoal Accent)
        ColoredFilterSectionCard(
            title = appString(R.string.test_filter_title),
            icon = Icons.Rounded.PlayCircle,
            accentColor = FilterCharcoal
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SupportedPlatform.entries.forEach { p ->
                    val selected = simPlatform == p
                    FilterChip(
                        selected = selected,
                        onClick = { simPlatform = p },
                        label = {
                            Text(
                                text = p.displayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else strongInk
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FilterCharcoal,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
            OutlinedTextField(
                value = simText,
                onValueChange = { simText = it },
                label = {
                    Text(
                        text = appString(R.string.test_offer_hint),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strongInk
                    )
                },
                textStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = strongInk),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onRunSimulator(simPlatform, simText, false) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, FilterBlue)
                ) {
                    Text(
                        text = appString(R.string.run_test_button),
                        fontWeight = FontWeight.Bold,
                        color = FilterBlue
                    )
                }
                Button(
                    onClick = { onRunSimulator(simPlatform, simText, true) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.onlineGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = appString(R.string.simulate_auto_accept_button),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (simulatorResult != null) {
                Text(
                    text = simulatorResult.reasonSummary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (simulatorResult.isMatch) ext.onlineGreen else ext.dangerRed
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ColoredFilterSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Column {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = accentColor.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun filterProfileLabel(preset: FilterProfilePreset): String {
    return when (preset) {
        FilterProfilePreset.NORMAL -> appString(R.string.profile_normal)
        FilterProfilePreset.HIGH -> appString(R.string.profile_high)
        FilterProfilePreset.LITE -> appString(R.string.profile_lite)
    }
}
