# My Garage Fleet Edition

Built on top of **[Vectura Garage](https://github.com/fearmikey/Vectura-Garage)** (MIT License, 100% FOSS, offline-first, zero ads or tracking).

## Prefilled Vehicles (First Launch)

1. **2020 Mitsubishi Attrage 1.2 MIVEC (Mirage G4 — 5-Speed Manual, 3A92)**
   - **Specs & Parts Cheat Sheet:** 3.0 L full synthetic (0W-20 / 5W-30 API SP / ILSAC GF-6), oil filter `MZ690070`, spark plugs `NGK LZFR5BI-11` (Iridium OEM) / `LZFR5B-11` (standard), air filter `1500A617`, cabin filter `7850A002`, manual gearbox oil `75W-80 GL-4 (~1.6 L)`, solid-tappet valvetrain (90,000 km clearance check), tire pressure `2.2 bar`, wipers `550 mm / 350 mm`.
   - **23-Task Official OEM + 5-Year Longevity Schedule (Exact km, Severe Climate):** Engine oil & filter (8,000 km / 12 mo), engine air filter (15,000 km / 12 mo), cabin filter (15,000 km / 12 mo), spark plugs (60,000 km / 48 mo — notes 90k OEM Iridium vs 30k standard nickel), throttle body & PCV valve cleaning (40,000 km / 36 mo), valve clearance check 3A92 (90,000 km / 60 mo), timing chain & water pump inspection (100,000 km / 60 mo), serpentine belt (60,000 km / 48 mo), front brake pads, discs & slide pin lube (40,000 km / 36 mo), rear brake drums, shoes & wheel cylinders (50,000 km / 36 mo), DOT 4 brake fluid (30,000 km / 24 mo), manual gearbox oil (60,000 km / 48 mo), clutch & release bearing inspection (80,000 km / 60 mo), coolant flush (60,000 km / 48 mo), A/C system & radiator cooling fan check (40,000 km / 24 mo), fuel filter (80,000 km / 60 mo), tire rotation (10,000 km), tires (50,000 km / 60 mo), 12V battery (40,000 km / 36 mo), suspension & engine mounts check (30,000 km / 24 mo), wipers (15,000 km / 12 mo), Visite technique (12 mo), Assurance & Vignette (12 mo).

2. **2017 Volkswagen Golf 7 1.2 TSI (EA211 — 6-Speed Manual MQ200)**
   - **Specs & Parts Cheat Sheet:** 4.0 L full synthetic VW 504 00 / 502 00 (5W-30 / 5W-40), oil filter `04E 115 561 H` / Mann `W 712/95`, spark plugs `NGK PZKER7A8EGS`, air filter `04E 129 620`, charcoal cabin filter `5Q0 819 653`, manual gearbox oil `VW G 052 512 A2 (~1.9 L)`, non-silicate coolant expansion tank `5Q0 121 407 M / AA` + VW G12evo, tire pressure `2.2 bar`, wipers `650 mm / 450 mm / 280 mm`.
   - **22-Task Official OEM + 5-Year Longevity Schedule (Exact km, Severe Climate):** Engine oil & filter (8,000 km / 12 mo), engine air filter (20,000 km / 24 mo), charcoal cabin filter (15,000 km / 12 mo), Iridium spark plugs (50,000 km / 48 mo), timing belt kit, water pump & rear water pump belt (100,000 km / 60 mo), water pump & thermostat housing leak check (50,000 km / 24 mo), intake valves carbon & PCV check (80,000 km / 60 mo), serpentine belt & tensioner (80,000 km / 60 mo), front brake pads, discs & slide pins (45,000 km / 36 mo), rear brake pads & discs EPB (60,000 km / 48 mo), DOT 4 LV brake fluid & hydraulic clutch bleed (30,000 km / 24 mo), manual MQ200 gearbox oil (60,000 km / 48 mo), clutch & hydraulic check (80,000 km / 60 mo), coolant flush G13 silicate-bag removal → G12evo (60,000 km / 48 mo), A/C system & radiator cooling check (40,000 km / 24 mo), tire rotation (10,000 km), tires (50,000 km / 60 mo), EFB/AGM battery (40,000 km / 36 mo), suspension, CV boots, engine mounts & turbo wastegate rod lube (30,000 km / 24 mo), wipers (15,000 km / 12 mo), Visite technique (12 mo), Assurance & Vignette (12 mo).

## Defaults & UI
- **Metric units** (`km`, `L`, `L/100km`, `bar`, `mm`) & **Tunisian Dinar (`TND` / `DT`)** by default (configurable in Settings).
- **Next Up Priority Planner:** Replaces the Driver's License dashboard tab with a unified **Next Up** screen across both cars, grouping upcoming and overdue maintenance by **High / Mid / Low** importance with quick vehicle & priority filters and one-tap jump to the car's schedule.
- **Google Drive Backup & Restore (100% FOSS):** Built into **Settings → Data & Synchronization** using OAuth 2.0 + PKCE (`drive.file` scope only) and Google Drive REST API v3 over OkHttp (zero Google Play Services). Backs up `My Garage Fleet/garage-backup.zip` automatically after changes & daily, and restores onto any phone with one tap. Optional `GOOGLE_DRIVE_CLIENT_ID` / `GOOGLE_DRIVE_CLIENT_SECRET` GitHub Actions secrets pre-fill builds automatically.
- **Material 3 Expressive** visual refresh: generous rounded containers (`24–32 dp`), expressive typography & spring navigation transitions, color-tinted vehicle hero cards with brand emblems, tonal Fleet Overview tiles, and Schedule status summary strip.

## Build & Install
```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build compact R8-optimized installable APK (~11 MB)
./gradlew assembleBenchmark
```
