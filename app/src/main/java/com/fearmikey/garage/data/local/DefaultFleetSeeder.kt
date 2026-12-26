package com.fearmikey.garage.data.local

import com.fearmikey.garage.BuildConfig
import com.fearmikey.garage.data.local.dao.IgnoredMaintenanceRuleDao
import com.fearmikey.garage.data.local.entity.CustomSpec
import com.fearmikey.garage.data.local.entity.CustomSpecGroup
import com.fearmikey.garage.data.local.entity.Drivetrain
import com.fearmikey.garage.data.local.entity.IgnoredMaintenanceRule
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.local.entity.VehiclePartsInfo
import com.fearmikey.garage.data.local.entity.VehicleSpecs
import com.fearmikey.garage.data.local.entity.VehicleType
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.ui.vehicle.VehicleLastTabStore
import com.fearmikey.garage.ui.vehicle.VehicleTab
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seeds the user's two vehicles (2020 Mitsubishi Attrage 1.2 and 2017 VW Golf 7 1.2 TSI)
 * along with accurate engine specs, auto-parts cheat sheets, clean tab defaults, and
 * irrelevant generic rule exclusions on first launch.
 *
 * Runs at most once per install and is skipped if vehicles already exist (e.g. restored backup).
 */
@Singleton
class DefaultFleetSeeder @Inject constructor(
    private val vehicleRepository: VehicleRepository,
    private val ignoredMaintenanceRuleDao: IgnoredMaintenanceRuleDao,
    private val preferencesRepository: PreferencesRepository,
    private val lastTabStore: VehicleLastTabStore,
) {
    private val mutex = Mutex()

    suspend fun seedIfNeeded() = mutex.withLock {
        if (preferencesRepository.defaultFleetSeeded.first()) return@withLock

        val existing = vehicleRepository.getAllVehicles().first()
        if (existing.isNotEmpty()) {
            preferencesRepository.setDefaultFleetSeeded(true)
            return@withLock
        }

        // Configure metric + TND + Fleet Overview + clean first-launch experience
        preferencesRepository.setUnitsType("metric")
        preferencesRepository.setCurrencyCode("TND")
        preferencesRepository.setShowFleetOverview(true)
        preferencesRepository.setOnboardingCompleted(true)
        preferencesRepository.setBuyMeACoffeeDontAskAgain(true)
        preferencesRepository.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
        preferencesRepository.setLastSeenVersionName(BuildConfig.VERSION_NAME)

        val defaultHiddenTabs = VehicleTab.serializeHidden(
            setOf(
                VehicleTab.MODS,
                VehicleTab.RECALLS,
                VehicleTab.KNOWLEDGE,
                VehicleTab.TRIPS,
            ),
        )
        preferencesRepository.setDefaultHiddenTabs(defaultHiddenTabs)

        val preferredTabOrder = VehicleTab.serializeOrder(
            listOf(
                VehicleTab.SCHEDULE,
                VehicleTab.TIMELINE,
                VehicleTab.FUEL,
                VehicleTab.EXPENSES,
                VehicleTab.PARTS,
                VehicleTab.SPECS,
                VehicleTab.DOCUMENTS,
                VehicleTab.MODS,
                VehicleTab.RECALLS,
                VehicleTab.KNOWLEDGE,
                VehicleTab.TRIPS,
            ),
        )

        val genericRulesToIgnore = listOf(
            // Both cars have Electric Power Steering (EPS) — no hydraulic power steering fluid.
            "Power steering fluid",
            // Replaced by dedicated vehicle-specific gearbox / CVT rules.
            "Automatic transmission fluid service",
            // US-centric cosmetic rules that clutter the schedule.
            "Rust prevention",
            "Paint protection",
        )

        // 1. 2017 Volkswagen Golf 7 1.2 TSI (inserted first so Attrage appears at top or side-by-side cleanly)
        val golfId = vehicleRepository.saveVehicle(
            Vehicle(
                year = 2017,
                make = "Volkswagen",
                model = "Golf 7",
                trim = "1.2 TSI (EA211)",
                drivetrain = Drivetrain.FWD,
                themeColor = 0xFF1565C0.toInt(),
                vehicleType = VehicleType.CAR,
                hiddenTabs = defaultHiddenTabs,
            ),
        )
        vehicleRepository.saveVehicleSpecs(
            vehicleId = golfId,
            specs = VehicleSpecs(
                vehicleId = golfId,
                engineCylinders = "4",
                displacementL = "1.2",
                engineHp = "110",
                fuelType = "Gasoline (Turbo Direct Injection)",
                transmissionStyle = "Manual",
                transmissionSpeeds = "6",
                bodyClass = "Hatchback (Mk7)",
                doors = "5",
                series = "1.2 TSI BlueMotion (EA211)",
                vehicleType = "Passenger Car",
                manufacturer = "Volkswagen AG",
                curbWeight = "1,210 kg",
                customSpecs = listOf(
                    CustomSpec("Engine Code", "EA211 (CYVB / CJZA)", CustomSpecGroup.ENGINE),
                    CustomSpec("Timing System", "Toothed Timing Belt + Separate Water Pump", CustomSpecGroup.ENGINE),
                    CustomSpec("Transmission", "Manual MQ200 (5/6-speed)", CustomSpecGroup.ENGINE),
                    CustomSpec("Oil Spec", "VW 504 00 / 502 00 (5W-30 / 5W-40)", CustomSpecGroup.ENGINE),
                    CustomSpec("Gearbox Oil", "VW G 052 512 A2 (75W GL-4, ~1.9 L)", CustomSpecGroup.ENGINE),
                    CustomSpec("Coolant Spec", "VW G12evo (Upgrade from G13; tank w/o silica: 5Q0 121 407 M)", CustomSpecGroup.ENGINE),
                    CustomSpec("Brake Fluid", "DOT 4 LV (VW 501 14)", CustomSpecGroup.OTHER),
                    CustomSpec("Battery Spec", "12V 60Ah EFB/AGM (Start-Stop)", CustomSpecGroup.BATTERY),
                ),
            ),
        )
        vehicleRepository.saveVehicleParts(
            VehiclePartsInfo(
                vehicleId = golfId,
                oilViscosity = "5W-30 / 5W-40 (VW 504 00 / 502 00)",
                oilCapacity = "4.0 L",
                oilFilterPartNumber = "VW 04E 115 561 H / Mann W 712/95",
                sparkPlugPartNumber = "NGK PZKER7A8EGS (VW 04E 905 612 C)",
                sparkPlugGap = "0.8 mm",
                engineAirFilterPartNumber = "VW 04E 129 620 / Mann C 27 009",
                cabinAirFilterPartNumber = "VW 5Q0 819 653 / Mann CUK 26 009",
                tireSizeFront = "205/55R16 (or 195/65R15)",
                tireSizeRear = "205/55R16 (or 195/65R15)",
                tirePsiFront = "2.2 bar",
                tirePsiRear = "2.2 bar",
                wiperBladeSizeDriver = "650 mm",
                wiperBladeSizePassenger = "450 mm",
                wiperBladeSizeRear = "280 mm",
            ),
        )
        genericRulesToIgnore.forEach { task ->
            ignoredMaintenanceRuleDao.ignoreRule(IgnoredMaintenanceRule(vehicleId = golfId, taskName = task))
        }
        preferencesRepository.setTabOrder(golfId, preferredTabOrder)

        // 2. 2020 Mitsubishi Attrage 1.2 (Mirage G4)
        val attrageId = vehicleRepository.saveVehicle(
            Vehicle(
                year = 2020,
                make = "Mitsubishi",
                model = "Attrage",
                trim = "1.2 MIVEC (Mirage G4)",
                drivetrain = Drivetrain.FWD,
                themeColor = 0xFFB71C1C.toInt(),
                vehicleType = VehicleType.CAR,
                hiddenTabs = defaultHiddenTabs,
            ),
        )
        vehicleRepository.saveVehicleSpecs(
            vehicleId = attrageId,
            specs = VehicleSpecs(
                vehicleId = attrageId,
                engineCylinders = "3",
                displacementL = "1.2",
                engineHp = "80",
                fuelType = "Gasoline (MIVEC)",
                transmissionStyle = "Manual",
                transmissionSpeeds = "5",
                bodyClass = "Sedan (Mirage G4)",
                doors = "4",
                series = "1.2 GLX / Invite (3A92)",
                vehicleType = "Passenger Car",
                manufacturer = "Mitsubishi Motors",
                curbWeight = "930 kg",
                customSpecs = listOf(
                    CustomSpec("Engine Code", "3A92 1.2L DOHC MIVEC (3-cyl, Solid Tappets)", CustomSpecGroup.ENGINE),
                    CustomSpec("Timing System", "Timing Chain (No belt replacement)", CustomSpecGroup.ENGINE),
                    CustomSpec("Transmission", "5-Speed Manual (F5M41 / F5MBB)", CustomSpecGroup.ENGINE),
                    CustomSpec("Oil Spec", "0W-20 / 5W-30 Full Synthetic (API SN/SP)", CustomSpecGroup.ENGINE),
                    CustomSpec("Gearbox Oil", "75W-80 API GL-4 (~1.6 L)", CustomSpecGroup.ENGINE),
                    CustomSpec("Coolant Spec", "Mitsubishi Super Long Life (Blue/Green, ~4.0 L)", CustomSpecGroup.ENGINE),
                    CustomSpec("Brake Fluid", "DOT 4", CustomSpecGroup.OTHER),
                    CustomSpec("Battery Spec", "12V 44–50Ah (B24L / 55B24L)", CustomSpecGroup.BATTERY),
                ),
            ),
        )
        vehicleRepository.saveVehicleParts(
            VehiclePartsInfo(
                vehicleId = attrageId,
                oilViscosity = "0W-20 / 5W-30 Full Synthetic",
                oilCapacity = "3.0 L",
                oilFilterPartNumber = "Mitsubishi MZ690070 / MD360935",
                sparkPlugPartNumber = "NGK LZFR5BI-11 / DILKR6D11G (x3)",
                sparkPlugGap = "1.1 mm",
                engineAirFilterPartNumber = "Mitsubishi 1500A617",
                cabinAirFilterPartNumber = "Mitsubishi 7850A002",
                tireSizeFront = "185/55R15 (or 175/65R14)",
                tireSizeRear = "185/55R15 (or 175/65R14)",
                tirePsiFront = "2.2 bar",
                tirePsiRear = "2.2 bar",
                wiperBladeSizeDriver = "550 mm",
                wiperBladeSizePassenger = "350 mm",
                wiperBladeSizeRear = "N/A",
            ),
        )
        genericRulesToIgnore.forEach { task ->
            ignoredMaintenanceRuleDao.ignoreRule(IgnoredMaintenanceRule(vehicleId = attrageId, taskName = task))
        }
        preferencesRepository.setTabOrder(attrageId, preferredTabOrder)
        lastTabStore.set(golfId, VehicleTab.SCHEDULE.ordinal)
        lastTabStore.set(attrageId, VehicleTab.SCHEDULE.ordinal)

        preferencesRepository.setDefaultVehicleId(attrageId)
        preferencesRepository.setDefaultFleetSeeded(true)
    }
}
