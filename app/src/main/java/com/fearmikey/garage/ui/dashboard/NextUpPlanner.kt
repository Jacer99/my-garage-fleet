package com.fearmikey.garage.ui.dashboard

import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.repository.ReminderStatus
import com.fearmikey.garage.data.schedule.DocumentExpirationReminder
import com.fearmikey.garage.data.schedule.MaintenanceSuggestion
import com.fearmikey.garage.ui.vehicle.VehicleTab

/**
 * Importance level for an actionable item on the dashboard's "Next Up" tab.
 */
enum class NextUpImportance(val rank: Int) {
    HIGH(0),
    MID(1),
    LOW(2),
}

/**
 * A single upcoming, overdue, or unlogged maintenance/document item surfaced across the entire fleet.
 */
data class NextUpItem(
    val id: String,
    val vehicle: Vehicle,
    val title: String,
    val categoryLabel: String,
    val importance: NextUpImportance,
    val status: ReminderStatus,
    val neverLogged: Boolean = false,
    val intervalMiles: Double? = null,
    val intervalMonths: Int? = null,
    val latestMileage: Double? = null,
    val nextDueMileage: Double? = null,
    val nextDueDate: Long? = null,
    val notes: String? = null,
    val targetTab: VehicleTab = VehicleTab.SCHEDULE,
) {
    /** Remaining canonical miles until due (negative when overdue), or null if no mileage due point. */
    val remainingMiles: Double?
        get() = if (nextDueMileage != null && latestMileage != null) nextDueMileage - latestMileage else null
}

/**
 * Classifies and ranks fleet-wide maintenance suggestions and document expirations into a
 * prioritized "Next Up" queue with HIGH / MID / LOW importance.
 */
object NextUpPlanner {

    fun importanceFor(suggestion: MaintenanceSuggestion, latestMileage: Double?): NextUpImportance {
        val critical = isCriticalTask(suggestion.rule.taskName, suggestion.rule.category)
        val mediumCore = isMediumCoreTask(suggestion.rule.taskName, suggestion.rule.category)

        return when {
            // Anything already overdue is always HIGH priority.
            suggestion.status == ReminderStatus.OVERDUE -> NextUpImportance.HIGH

            // Upcoming items: safety/engine critical -> HIGH, everything else -> MID.
            suggestion.status == ReminderStatus.UPCOMING -> {
                if (critical) NextUpImportance.HIGH else NextUpImportance.MID
            }

            // Never logged yet: prioritize by mechanical importance so the user knows what to verify first.
            suggestion.neverLogged -> when {
                critical -> NextUpImportance.HIGH
                mediumCore -> NextUpImportance.MID
                else -> NextUpImportance.LOW
            }

            // Tracked and on track: elevate critical items that are within 25% of their mileage interval.
            else -> {
                val interval = suggestion.rule.intervalMiles
                val nextDue = suggestion.nextDueMileage
                val approaching = (interval != null && interval > 0.0 && nextDue != null && latestMileage != null) &&
                    ((nextDue - latestMileage) <= interval * 0.25)
                when {
                    critical && approaching -> NextUpImportance.MID
                    else -> NextUpImportance.LOW
                }
            }
        }
    }

    fun importanceFor(doc: DocumentExpirationReminder): NextUpImportance = when (doc.status) {
        ReminderStatus.OVERDUE -> NextUpImportance.HIGH
        ReminderStatus.UPCOMING -> NextUpImportance.HIGH
        else -> NextUpImportance.LOW
    }

    fun fromSuggestion(
        vehicle: Vehicle,
        latestMileage: Double?,
        suggestion: MaintenanceSuggestion,
    ): NextUpItem = NextUpItem(
        id = "maint_${vehicle.id}_${suggestion.rule.taskName}",
        vehicle = vehicle,
        title = suggestion.rule.taskName,
        categoryLabel = suggestion.rule.category.displayName,
        importance = importanceFor(suggestion, latestMileage),
        status = suggestion.status,
        neverLogged = suggestion.neverLogged,
        intervalMiles = suggestion.rule.intervalMiles,
        intervalMonths = suggestion.rule.intervalMonths,
        latestMileage = latestMileage,
        nextDueMileage = suggestion.nextDueMileage,
        nextDueDate = suggestion.nextDueDate,
        notes = suggestion.rule.notes,
        targetTab = VehicleTab.SCHEDULE,
    )

    fun fromDocument(
        vehicle: Vehicle,
        doc: DocumentExpirationReminder,
    ): NextUpItem = NextUpItem(
        id = "doc_${vehicle.id}_${doc.idKey}",
        vehicle = vehicle,
        title = doc.title,
        categoryLabel = "Documents",
        importance = importanceFor(doc),
        status = doc.status,
        neverLogged = false,
        nextDueDate = doc.expirationDate,
        targetTab = VehicleTab.DOCUMENTS,
    )

    /**
     * Orders items by Importance (HIGH -> MID -> LOW), then urgency (Overdue -> Upcoming -> Never logged -> OK),
     * then soonest remaining mileage/date.
     */
    fun sort(items: List<NextUpItem>): List<NextUpItem> = items.sortedWith(
        compareBy<NextUpItem>(
            { it.importance.rank },
            { urgencyRank(it) },
            { it.remainingMiles ?: Double.MAX_VALUE },
            { it.nextDueDate ?: Long.MAX_VALUE },
            { it.vehicle.id },
            { it.title },
        ),
    )

    private fun urgencyRank(item: NextUpItem): Int = when {
        item.status == ReminderStatus.OVERDUE -> 0
        item.status == ReminderStatus.UPCOMING -> 1
        item.neverLogged -> 2
        item.status == ReminderStatus.OK -> 3
        else -> 4
    }

    private fun isCriticalTask(taskName: String, category: MaintenanceCategory): Boolean {
        val lower = taskName.lowercase()
        return lower.contains("engine oil") ||
            lower.contains("timing") ||
            lower.contains("water pump") ||
            lower.contains("coolant") ||
            lower.contains("brake fluid") ||
            lower.contains("brake pad") ||
            lower.contains("visite technique") ||
            lower.contains("technical inspection") ||
            lower.contains("insurance") ||
            lower.contains("vignette") ||
            category == MaintenanceCategory.INSPECTION
    }

    private fun isMediumCoreTask(taskName: String, category: MaintenanceCategory): Boolean {
        val lower = taskName.lowercase()
        return category in setOf(
            MaintenanceCategory.ENGINE,
            MaintenanceCategory.BRAKES,
            MaintenanceCategory.DRIVETRAIN,
            MaintenanceCategory.SUSPENSION,
            MaintenanceCategory.BATTERY,
        ) ||
            lower.contains("coolant") ||
            lower.contains("gearbox") ||
            lower.contains("transmission") ||
            lower.contains("engine air") ||
            lower.contains("fuel filter") ||
            lower.contains("tire replacement")
    }
}
