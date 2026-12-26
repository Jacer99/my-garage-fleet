package com.fearmikey.garage.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.repository.ReminderStatus
import com.fearmikey.garage.ui.components.BrandEmblem
import com.fearmikey.garage.ui.components.EmptyState
import com.fearmikey.garage.ui.components.StatusChip
import com.fearmikey.garage.ui.components.verticalScrollbar
import com.fearmikey.garage.ui.theme.StatusOk
import com.fearmikey.garage.ui.theme.StatusOverdue
import com.fearmikey.garage.ui.theme.StatusUpcoming
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.formatTaskName
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.vehicle.VehicleTab
import kotlin.math.abs

/**
 * Fleet-wide "Next Up" screen replacing the Driver's License tab.
 * Shows what needs attention next across all vehicles, ranked by High / Mid / Low importance.
 */
@Composable
fun NextUpTab(
    items: List<NextUpItem>,
    vehicles: List<Vehicle>,
    unitSystem: UnitSystem,
    onOpenItem: (vehicleId: Long, tab: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedImportance by remember { mutableStateOf<NextUpImportance?>(null) }
    var selectedVehicleId by remember { mutableStateOf<Long?>(null) }

    val vehicleFiltered = remember(items, selectedVehicleId) {
        if (selectedVehicleId == null) items else items.filter { it.vehicle.id == selectedVehicleId }
    }

    val highCount = remember(vehicleFiltered) { vehicleFiltered.count { it.importance == NextUpImportance.HIGH } }
    val midCount = remember(vehicleFiltered) { vehicleFiltered.count { it.importance == NextUpImportance.MID } }
    val lowCount = remember(vehicleFiltered) { vehicleFiltered.count { it.importance == NextUpImportance.LOW } }

    val visibleItems = remember(vehicleFiltered, selectedImportance) {
        if (selectedImportance == null) vehicleFiltered
        else vehicleFiltered.filter { it.importance == selectedImportance }
    }

    if (items.isEmpty()) {
        EmptyState(
            message = "All caught up! Add a vehicle or check your schedules to see upcoming maintenance here.",
            icon = Icons.Outlined.EventAvailable,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .verticalScrollbar(listState),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Expressive 3-tile Importance Overview (tap any tile to toggle filter)
        item(key = "next_up_summary") {
            NextUpPrioritySummaryCard(
                highCount = highCount,
                midCount = midCount,
                lowCount = lowCount,
                selectedImportance = selectedImportance,
                onSelectImportance = { clicked ->
                    selectedImportance = if (selectedImportance == clicked) null else clicked
                },
            )
        }

        // 2. Vehicle filter pills (only shown when managing 2+ vehicles)
        if (vehicles.size > 1) {
            item(key = "vehicle_filter_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedVehicleId == null,
                        onClick = { selectedVehicleId = null },
                        shape = CircleShape,
                        label = { Text("All Cars", fontWeight = FontWeight.SemiBold) },
                    )
                    vehicles.forEach { vehicle ->
                        val shortName = listOfNotNull(vehicle.year?.toString(), vehicle.model.ifBlank { vehicle.make })
                            .joinToString(" ")
                        FilterChip(
                            selected = selectedVehicleId == vehicle.id,
                            onClick = {
                                selectedVehicleId = if (selectedVehicleId == vehicle.id) null else vehicle.id
                            },
                            shape = CircleShape,
                            leadingIcon = if (vehicle.make.isNotBlank()) {
                                { BrandEmblem(make = vehicle.make, vehicleType = vehicle.vehicleType, size = 18.dp) }
                            } else {
                                null
                            },
                            label = { Text(shortName, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = (vehicle.themeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary)
                                    .copy(alpha = 0.18f),
                            ),
                        )
                    }
                }
            }
        }

        // 3. Sectioned or filtered items
        if (visibleItems.isEmpty()) {
            item(key = "filtered_empty") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = StatusOk,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nothing in this priority level",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Tap the active filter tile above to view all upcoming tasks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            val grouped = visibleItems.groupBy { it.importance }
            NextUpImportance.entries.forEach { level ->
                val group = grouped[level].orEmpty()
                if (group.isNotEmpty()) {
                    item(key = "header_${level.name}") {
                        ImportanceSectionHeader(level = level, count = group.size)
                    }
                    items(group, key = { it.id }) { item ->
                        NextUpCard(
                            item = item,
                            unitSystem = unitSystem,
                            onClick = { onOpenItem(item.vehicle.id, item.targetTab.ordinal) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NextUpPrioritySummaryCard(
    highCount: Int,
    midCount: Int,
    lowCount: Int,
    selectedImportance: NextUpImportance?,
    onSelectImportance: (NextUpImportance) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Next Up Overview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (selectedImportance != null) {
                    Surface(
                        onClick = { onSelectImportance(selectedImportance) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = "Show All",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PriorityTile(
                    level = NextUpImportance.HIGH,
                    label = "High",
                    count = highCount,
                    selected = selectedImportance == NextUpImportance.HIGH,
                    icon = Icons.Outlined.PriorityHigh,
                    accentColor = StatusOverdue,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    onClick = { onSelectImportance(NextUpImportance.HIGH) },
                    modifier = Modifier.weight(1f),
                )
                PriorityTile(
                    level = NextUpImportance.MID,
                    label = "Mid",
                    count = midCount,
                    selected = selectedImportance == NextUpImportance.MID,
                    icon = Icons.Outlined.Schedule,
                    accentColor = StatusUpcoming,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onSelectImportance(NextUpImportance.MID) },
                    modifier = Modifier.weight(1f),
                )
                PriorityTile(
                    level = NextUpImportance.LOW,
                    label = "Low",
                    count = lowCount,
                    selected = selectedImportance == NextUpImportance.LOW,
                    icon = Icons.Outlined.CheckCircle,
                    accentColor = StatusOk,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onSelectImportance(NextUpImportance.LOW) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PriorityTile(
    level: NextUpImportance,
    label: String,
    count: Int,
    selected: Boolean,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor.copy(alpha = if (selected) 1f else 0.72f),
        contentColor = contentColor,
        border = if (selected) BorderStroke(2.dp, accentColor) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = level.name,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ImportanceSectionHeader(
    level: NextUpImportance,
    count: Int,
) {
    val (title, subtitle, color) = when (level) {
        NextUpImportance.HIGH -> Triple("High Importance", "Safety, engine & overdue items", StatusOverdue)
        NextUpImportance.MID -> Triple("Mid Importance", "Core mechanical & upcoming services", StatusUpcoming)
        NextUpImportance.LOW -> Triple("Low Importance", "Routine wear & on-track items", StatusOk)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.14f),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun NextUpCard(
    item: NextUpItem,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
) {
    val carAccent = item.vehicle.themeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val (badgeLabel, badgeIcon, badgeBg, badgeFg) = when (item.importance) {
        NextUpImportance.HIGH -> Quad(
            "HIGH",
            Icons.Outlined.WarningAmber,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        NextUpImportance.MID -> Quad(
            "MID",
            Icons.Outlined.Schedule,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        NextUpImportance.LOW -> Quad(
            "LOW",
            Icons.Outlined.CheckCircle,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }

    val carLabel = listOfNotNull(item.vehicle.year?.toString(), item.vehicle.make, item.vehicle.model)
        .filter { it.isNotBlank() }
        .joinToString(" ")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            width = if (item.status == ReminderStatus.OVERDUE) 1.5.dp else 1.dp,
            color = if (item.status == ReminderStatus.OVERDUE) StatusOverdue.copy(alpha = 0.5f) else carAccent.copy(alpha = 0.16f),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Top row: Vehicle pill + Importance pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = carAccent.copy(alpha = 0.12f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.vehicle.make.isNotBlank()) {
                            BrandEmblem(
                                make = item.vehicle.make,
                                vehicleType = item.vehicle.vehicleType,
                                size = 16.dp,
                            )
                        }
                        Text(
                            text = carLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    contentColor = badgeFg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = badgeFg,
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Task title
            Text(
                text = formatTaskName(item.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Due / interval line
            val dueSummary = buildDueSummary(item, unitSystem)
            Text(
                text = dueSummary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.status == ReminderStatus.OVERDUE) FontWeight.SemiBold else FontWeight.Normal,
                color = if (item.status == ReminderStatus.OVERDUE) StatusOverdue else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 3.dp),
            )

            item.notes?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer: status pill + open hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.neverLogged) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = stringResource(R.string.sugg_no_record_chip),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                } else {
                    StatusChip(status = item.status)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (item.targetTab == VehicleTab.DOCUMENTS) "Open Documents" else "Log in Schedule",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun buildDueSummary(item: NextUpItem, unitSystem: UnitSystem): String {
    if (item.neverLogged) {
        val interval = listOfNotNull(
            item.intervalMiles?.let { UnitConverter.formatDistance(it, unitSystem) },
            item.intervalMonths?.let { stringResource(R.string.sugg_months_short, it) },
        ).joinToString(" / ")
        return if (interval.isNotBlank()) "Recommended every $interval · Tap to log last service"
        else "Tap to log last service"
    }

    val parts = mutableListOf<String>()
    val remaining = item.remainingMiles
    if (remaining != null) {
        if (remaining <= 0.0) {
            parts += "Overdue by ${UnitConverter.formatDistance(abs(remaining), unitSystem)}"
        } else {
            parts += "In ${UnitConverter.formatDistance(remaining, unitSystem)}"
        }
    }
    item.nextDueMileage?.let {
        parts += "due at ${UnitConverter.formatDistance(it, unitSystem)}"
    }
    item.nextDueDate?.let {
        parts += "by ${it.toDisplayDate()}"
    }
    return parts.joinToString(" · ").ifBlank { item.categoryLabel }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
