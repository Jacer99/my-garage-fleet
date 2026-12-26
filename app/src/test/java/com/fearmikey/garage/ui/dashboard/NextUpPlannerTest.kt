package com.fearmikey.garage.ui.dashboard

import com.fearmikey.garage.data.local.entity.Drivetrain
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.repository.ReminderStatus
import com.fearmikey.garage.data.schedule.MaintenanceRule
import com.fearmikey.garage.data.schedule.MaintenanceSuggestion
import org.junit.Assert.assertEquals
import org.junit.Test

class NextUpPlannerTest {

    private val golf = Vehicle(id = 1, year = 2017, make = "Volkswagen", model = "Golf 7", drivetrain = Drivetrain.FWD)
    private val attrage = Vehicle(id = 2, year = 2020, make = "Mitsubishi", model = "Attrage", drivetrain = Drivetrain.FWD)

    private fun suggestion(
        taskName: String,
        category: MaintenanceCategory,
        status: ReminderStatus,
        neverLogged: Boolean = false,
        intervalMiles: Double? = 6_000.0,
        nextDueMileage: Double? = null,
    ) = MaintenanceSuggestion(
        rule = MaintenanceRule(taskName = taskName, category = category, intervalMiles = intervalMiles, intervalMonths = 12),
        lastServiceMileage = if (neverLogged) null else 50_000.0,
        lastServiceDate = if (neverLogged) null else 1_700_000_000_000L,
        nextDueMileage = nextDueMileage,
        nextDueDate = null,
        status = status,
        neverLogged = neverLogged,
    )

    @Test
    fun `any overdue task is classified as HIGH importance`() {
        val overdueWipers = suggestion("Wiper blade replacement", MaintenanceCategory.BODY, ReminderStatus.OVERDUE)
        assertEquals(NextUpImportance.HIGH, NextUpPlanner.importanceFor(overdueWipers, latestMileage = 60_000.0))
    }

    @Test
    fun `unlogged tasks split accurately into HIGH, MID, and LOW`() {
        val oil = suggestion("Engine oil change", MaintenanceCategory.FLUIDS, ReminderStatus.OK, neverLogged = true)
        val timing = suggestion("Timing belt kit & water pump", MaintenanceCategory.ENGINE, ReminderStatus.OK, neverLogged = true)
        val gearbox = suggestion("Manual gearbox oil change", MaintenanceCategory.FLUIDS, ReminderStatus.OK, neverLogged = true)
        val clutch = suggestion("Clutch & hydraulic fluid check", MaintenanceCategory.DRIVETRAIN, ReminderStatus.OK, neverLogged = true)
        val wipers = suggestion("Wiper blade replacement", MaintenanceCategory.BODY, ReminderStatus.OK, neverLogged = true)

        assertEquals(NextUpImportance.HIGH, NextUpPlanner.importanceFor(oil, latestMileage = null))
        assertEquals(NextUpImportance.HIGH, NextUpPlanner.importanceFor(timing, latestMileage = null))
        assertEquals(NextUpImportance.MID, NextUpPlanner.importanceFor(gearbox, latestMileage = null))
        assertEquals(NextUpImportance.MID, NextUpPlanner.importanceFor(clutch, latestMileage = null))
        assertEquals(NextUpImportance.LOW, NextUpPlanner.importanceFor(wipers, latestMileage = null))
    }

    @Test
    fun `sort orders HIGH overdue first, then upcoming, then MID, then LOW`() {
        val lowItem = NextUpPlanner.fromSuggestion(
            attrage,
            52_000.0,
            suggestion("Wiper blade replacement", MaintenanceCategory.BODY, ReminderStatus.OK, neverLogged = true),
        )
        val midItem = NextUpPlanner.fromSuggestion(
            attrage,
            52_000.0,
            suggestion("Manual gearbox oil change", MaintenanceCategory.FLUIDS, ReminderStatus.UPCOMING, nextDueMileage = 52_200.0),
        )
        val highUpcoming = NextUpPlanner.fromSuggestion(
            golf,
            52_000.0,
            suggestion("Engine oil change", MaintenanceCategory.FLUIDS, ReminderStatus.UPCOMING, nextDueMileage = 52_300.0),
        )
        val highOverdue = NextUpPlanner.fromSuggestion(
            golf,
            55_000.0,
            suggestion("Timing belt kit & water pump", MaintenanceCategory.ENGINE, ReminderStatus.OVERDUE, nextDueMileage = 54_000.0),
        )

        val sorted = NextUpPlanner.sort(listOf(lowItem, midItem, highUpcoming, highOverdue))
        assertEquals(
            listOf(highOverdue.id, highUpcoming.id, midItem.id, lowItem.id),
            sorted.map { it.id },
        )
    }
}
