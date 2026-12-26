# My Garage Fleet Edition

Built on top of **[Vectura Garage](https://github.com/fearmikey/Vectura-Garage)** (MIT License, 100% FOSS, offline-first, zero ads or tracking).

## Prefilled Vehicles (First Launch)

1. **2020 Mitsubishi Attrage 1.2 MIVEC (Mirage G4 — 5-Speed Manual, 3A92)**
   - **Specs & Parts Cheat Sheet:** 3.0 L full synthetic (0W-20 / 5W-30), oil filter `MZ690070`, spark plugs `NGK LZFR5BI-11`, air filter `1500A617`, cabin filter `7850A002`, manual gearbox oil `75W-80 GL-4 (~1.6 L)`, tire pressure `2.2 bar`, wipers `550 mm / 350 mm`.
   - **20-Task Maintenance Schedule (Exact km):** Engine oil & filter (10,000 km / 12 mo), engine air filter (20,000 km), cabin filter (15,000 km), spark plugs (40,000 km), timing chain & water pump inspection (100,000 km), serpentine belt (60,000 km), front brake pads & discs (40,000 km), rear brake drums & shoes (60,000 km), DOT 4 brake fluid (40,000 km / 24 mo), manual gearbox oil (60,000 km), clutch & release bearing inspection (80,000 km), coolant flush (60,000 km), fuel filter (80,000 km), tire rotation (10,000 km), tires (50,000 km), 12V battery (40,000 km / 36 mo), suspension check (30,000 km), wipers (15,000 km), Visite technique (12 mo), Assurance & Vignette (12 mo).

2. **2017 Volkswagen Golf 7 1.2 TSI (EA211 — 6-Speed Manual MQ200)**
   - **Specs & Parts Cheat Sheet:** 4.0 L full synthetic VW 504 00 / 502 00 (5W-30 / 5W-40), oil filter `04E 115 561 H` / Mann `W 712/95`, spark plugs `NGK PZKER7A8EGS`, air filter `04E 129 620`, charcoal cabin filter `5Q0 819 653`, manual gearbox oil `VW G 052 512 A2 (~1.9 L)`, tire pressure `2.2 bar`, wipers `650 mm / 450 mm / 280 mm`.
   - **20-Task Maintenance Schedule (Exact km):** Engine oil & filter (10,000 km / 12 mo), engine air filter (30,000 km), charcoal cabin filter (20,000 km), Iridium spark plugs (60,000 km), timing belt kit & water pump (120,000 km / 60 mo), water pump & thermostat housing leak check (60,000 km), serpentine belt (90,000 km), front brake pads & discs (45,000 km), rear brake pads & discs EPB (60,000 km), DOT 4 LV brake fluid (40,000 km / 24 mo), manual gearbox oil (60,000 km), clutch & hydraulic fluid check (80,000 km), G12evo/G13 coolant (80,000 km), tire rotation (10,000 km), tires (50,000 km), EFB/AGM battery (40,000 km / 36 mo), suspension & turbo wastegate check (30,000 km), wipers (15,000 km), Visite technique (12 mo), Assurance & Vignette (12 mo).

## Defaults & UI
- **Metric units** (`km`, `L`, `L/100km`, `bar`, `mm`) & **Tunisian Dinar (`TND` / `DT`)** by default (configurable in Settings).
- **Material 3 Expressive** visual refresh: generous rounded containers (`24–32 dp`), expressive typography & spring navigation transitions, color-tinted vehicle hero cards with brand emblems, tonal Fleet Overview tiles, and Schedule status summary strip.

## Build & Install
```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build compact R8-optimized installable APK (~11 MB)
./gradlew assembleBenchmark
```
