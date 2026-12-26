package com.fearmikey.garage.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.ui.theme.GarageTheme
import com.fearmikey.garage.ui.util.SampleData
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import java.io.File

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import com.fearmikey.garage.data.fuel.FuelEconomyEntry
import com.fearmikey.garage.ui.dashboard.FuelTrendChart

/** Summary card for a [Vehicle], used in the Dashboard grid/list. */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun VehicleCard(
    vehicle: Vehicle,
    latestMileage: Double?,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedContentScope,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageFile: File? = null,
    imageFiles: List<Pair<File, Float>> = emptyList(),
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    avgMpg: Double? = null,
    fuelEntries: List<FuelEconomyEntry> = emptyList(),
    overdueReminderCount: Int = 0,
    upcomingReminderCount: Int = 0,
    onOpenReminders: (() -> Unit)? = null,
    onFuelGraphClick: (() -> Unit)? = null,
    onUpdateMileage: (() -> Unit)? = null,
    onOpenFuel: (() -> Unit)? = null,
) {
    val effectiveImageFiles: List<Pair<File, Float>> = remember(imageFile, imageFiles, vehicle) {
        if (imageFiles.isNotEmpty()) imageFiles
        else if (imageFile != null && imageFile.exists()) listOf(Pair(imageFile, vehicle.imageOffsetY))
        else emptyList()
    }

    val accentColor = vehicle.themeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f)),
    ) {
        Column {
            with(sharedTransitionScope) {
                val heroGradient = Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f),
                        accentColor.copy(alpha = 0.08f),
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (effectiveImageFiles.isNotEmpty()) 21f / 9f else 3.2f)
                        .background(heroGradient)
                        .sharedElement(
                            rememberSharedContentState(key = "vehicle-image-${vehicle.id}"),
                            animatedVisibilityScope = animatedVisibilityScope,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (effectiveImageFiles.isNotEmpty()) {
                        if (effectiveImageFiles.size == 1) {
                            val firstImage = effectiveImageFiles.first()
                            AsyncImage(
                                model = firstImage.first,
                                contentDescription = vehicleLabel(vehicle),
                                contentScale = ContentScale.Crop,
                                alignment = BiasAlignment(0f, firstImage.second),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            val pagerState = rememberPagerState(pageCount = { effectiveImageFiles.size })
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                val currentImage = effectiveImageFiles[page]
                                AsyncImage(
                                    model = currentImage.first,
                                    contentDescription = vehicleLabel(vehicle),
                                    contentScale = ContentScale.Crop,
                                    alignment = BiasAlignment(0f, currentImage.second),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f),
                                        shape = CircleShape,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                repeat(effectiveImageFiles.size) { iteration ->
                                    val color = if (pagerState.currentPage == iteration) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(color, shape = CircleShape)
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    modifier = Modifier.size(56.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (vehicle.make.isNotBlank()) {
                                            BrandEmblem(
                                                make = vehicle.make,
                                                vehicleType = vehicle.vehicleType,
                                                size = 38.dp,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (vehicle.isMotorcycle) Icons.Outlined.TwoWheeler else Icons.Outlined.DirectionsCar,
                                                contentDescription = null,
                                                tint = accentColor,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = vehicleLabel(vehicle),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (vehicle.trim.isNotBlank()) {
                                        Text(
                                            text = vehicle.trim,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                if (effectiveImageFiles.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (vehicle.make.isNotBlank()) {
                            BrandEmblem(
                                make = vehicle.make,
                                vehicleType = vehicle.vehicleType,
                                size = 36.dp,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vehicleLabel(vehicle),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (vehicle.trim.isNotBlank()) {
                                Text(
                                    text = vehicle.trim,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val mileageText = latestMileage?.let { UnitConverter.formatDistance(it, unitSystem) } ?: stringResource(R.string.vehicle_card_no_mileage)
                    StatChip(
                        text = mileageText,
                        icon = Icons.Outlined.Speed,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onUpdateMileage,
                    )

                    if (onOpenReminders != null) {
                        StatChip(
                            text = stringResource(R.string.tab_schedule),
                            icon = Icons.Outlined.BuildCircle,
                            containerColor = accentColor.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onOpenReminders,
                        )
                    }

                    if (avgMpg != null && avgMpg > 0.0) {
                        StatChip(
                            text = UnitConverter.formatFuelEconomy(avgMpg, unitSystem),
                            icon = Icons.Outlined.LocalGasStation,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = onOpenFuel,
                        )
                    }

                    if (overdueReminderCount > 0) {
                        StatChip(
                            text = stringResource(R.string.fleet_overdue_count, overdueReminderCount),
                            icon = Icons.Outlined.WarningAmber,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            onClick = onOpenReminders,
                        )
                    } else if (upcomingReminderCount > 0) {
                        StatChip(
                            text = stringResource(R.string.fleet_due_soon_count, upcomingReminderCount),
                            icon = Icons.Outlined.Notifications,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            onClick = onOpenReminders,
                        )
                    }
                }

                if (fuelEntries.size >= 2) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FuelTrendChart(
                        entries = fuelEntries,
                        unitSystem = unitSystem,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onFuelGraphClick != null) {
                                    Modifier.clickable(onClick = onFuelGraphClick)
                                } else {
                                    Modifier
                                }
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = containerColor,
            contentColor = contentColor,
            shape = CircleShape,
            modifier = modifier,
        ) {
            StatChipContent(text = text, icon = icon, contentColor = contentColor)
        }
    } else {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = CircleShape,
            modifier = modifier,
        ) {
            StatChipContent(text = text, icon = icon, contentColor = contentColor)
        }
    }
}

@Composable
private fun StatChipContent(
    text: String,
    icon: ImageVector,
    contentColor: Color,
) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = contentColor,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun vehicleLabel(vehicle: Vehicle): String {
    val name = listOfNotNull(vehicle.year?.toString(), vehicle.make, vehicle.model)
        .filter { it.isNotBlank() }.joinToString(" ")
    return name.ifBlank { vehicle.vin }.ifBlank { stringResource(R.string.vehicle_unnamed) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(showBackground = true)
@Composable
private fun VehicleCardPreview() {
    GarageTheme {
        SharedTransitionLayout {
            AnimatedContent(targetState = Unit, label = "VehicleCardPreview") { target ->
                if (target == Unit) {
                    VehicleCard(
                        vehicle = SampleData.tacoma,
                        latestMileage = SampleData.TACOMA_LATEST_MILEAGE,
                        imageFile = null,
                        avgMpg = 21.5,
                        overdueReminderCount = 1,
                        upcomingReminderCount = 2,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedContent,
                        onClick = {},
                    )
                }
            }
        }
    }
}
