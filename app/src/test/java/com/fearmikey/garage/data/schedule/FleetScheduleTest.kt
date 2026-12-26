package com.fearmikey.garage.data.schedule

import com.fearmikey.garage.data.local.entity.Drivetrain
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.ui.util.AppCurrency
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetScheduleTest {

    private val attrage = Vehicle(
        id = 1,
        year = 2020,
        make = "Mitsubishi",
        model = "Attrage",
        trim = "1.2 MIVEC (Mirage G4)",
        drivetrain = Drivetrain.FWD,
    )

    private val golf7 = Vehicle(
        id = 2,
        year = 2017,
        make = "Volkswagen",
        model = "Golf 7",
        trim = "1.2 TSI (EA211)",
        drivetrain = Drivetrain.FWD,
    )

    private val ignoredDefaults = setOf(
        "Power steering fluid",
        "Automatic transmission fluid service",
        "Rust prevention",
        "Paint protection",
    )

    @Test
    fun `Mitsubishi Attrage 2020 gets complete exact-km maintenance schedule without duplicates`() {
        val suggestions = MaintenanceScheduleEngine.suggestionsFor(
            vehicle = attrage,
            latestMileage = 0.0,
            records = emptyList(),
            ignoredTaskNames = ignoredDefaults,
        )

        val byName = suggestions.associateBy { it.rule.taskName }
        assertEquals(suggestions.size, byName.size)
        assertEquals(23, suggestions.size)

        fun kmInterval(task: String): Int =
            UnitConverter.displayDistanceValue(byName.getValue(task).rule.intervalMiles!!, UnitSystem.METRIC)

        assertEquals(8_000, kmInterval("Engine oil change"))
        assertEquals(15_000, kmInterval("Engine air filter replacement"))
        assertEquals(15_000, kmInterval("Cabin air filter replacement"))
        assertEquals(60_000, kmInterval("Spark plug replacement"))
        assertEquals(40_000, kmInterval("Throttle body & PCV valve cleaning"))
        assertEquals(90_000, kmInterval("Valve clearance check (3A92)"))
        assertEquals(100_000, kmInterval("Timing chain & water pump inspection"))
        assertEquals(60_000, kmInterval("Serpentine belt replacement"))
        assertEquals(40_000, kmInterval("Brake pad replacement"))
        assertEquals(50_000, kmInterval("Rear brake drums & shoes inspection"))
        assertEquals(30_000, kmInterval("Brake fluid flush"))
        assertEquals(60_000, kmInterval("Manual gearbox oil change"))
        assertEquals(80_000, kmInterval("Clutch & release bearing inspection"))
        assertEquals(60_000, kmInterval("Coolant flush"))
        assertEquals(40_000, kmInterval("A/C system & radiator cooling check"))
        assertEquals(80_000, kmInterval("Fuel filter / strainer service"))
        assertEquals(12, byName.getValue("Technical inspection (Visite technique)").rule.intervalMonths)
        assertEquals(12, byName.getValue("Insurance & Vignette renewal").rule.intervalMonths)
    }

    @Test
    fun `VW Golf 7 2017 1_2 TSI gets complete exact-km maintenance schedule without duplicates`() {
        val suggestions = MaintenanceScheduleEngine.suggestionsFor(
            vehicle = golf7,
            latestMileage = 0.0,
            records = emptyList(),
            ignoredTaskNames = ignoredDefaults,
        )

        val byName = suggestions.associateBy { it.rule.taskName }
        assertEquals(suggestions.size, byName.size)
        assertEquals(22, suggestions.size)

        fun kmInterval(task: String): Int =
            UnitConverter.displayDistanceValue(byName.getValue(task).rule.intervalMiles!!, UnitSystem.METRIC)

        assertEquals(8_000, kmInterval("Engine oil change"))
        assertEquals(20_000, kmInterval("Engine air filter replacement"))
        assertEquals(15_000, kmInterval("Cabin air filter replacement"))
        assertEquals(50_000, kmInterval("Spark plug replacement"))
        assertEquals(100_000, kmInterval("Timing belt kit & water pump"))
        assertEquals(60, byName.getValue("Timing belt kit & water pump").rule.intervalMonths)
        assertEquals(50_000, kmInterval("Water pump & thermostat housing check"))
        assertEquals(80_000, kmInterval("Intake valves carbon & PCV check"))
        assertEquals(80_000, kmInterval("Serpentine belt replacement"))
        assertEquals(45_000, kmInterval("Brake pad replacement"))
        assertEquals(60_000, kmInterval("Rear brake pads & discs"))
        assertEquals(30_000, kmInterval("Brake fluid flush"))
        assertEquals(60_000, kmInterval("Manual gearbox oil change"))
        assertEquals(80_000, kmInterval("Clutch & hydraulic fluid check"))
        assertEquals(60_000, kmInterval("Coolant flush"))
        assertEquals(40_000, kmInterval("A/C system & radiator cooling check"))
        assertEquals(12, byName.getValue("Technical inspection (Visite technique)").rule.intervalMonths)
    }

    @Test
    fun `Tunisian Dinar currency is configured with symbol after amount`() {
        assertEquals(AppCurrency.TND, AppCurrency.fromCode("tnd"))
        assertEquals("DT", AppCurrency.TND.symbol)
        assertTrue(AppCurrency.isSymbolAfterAmount(AppCurrency.TND.symbol))
    }
}
