# 04 — Audit

Checked 2026-11-28 on the Linux checkout. This is a private, unpublished build.

## Strings

User-facing copy lives in `strike/Resources/Localizable.xcstrings` (German source, English alongside). The About string is the only sentence that names 5.56, 9x19, 7.62, DMR, or shotgun-as-class. It says they are classes, not brands.

Searched the Swift sources for `URLSession`, commercial titles, and publisher names. None appear in UI or simulation code. Callout ids are `contact`, `planted`, `reloading`, and the catalog lines are original German.

Weapon names: Kante, Zunder, Raspel, Taktelle, Leiste, Grat, Saeule, Lot, Keil, Wurfkern, Blitzkapsel, Nebelmarke. Rank names are in `RankTable`. A test rejects a ban list of commercial tokens on those names and on the map ids.

## Screens

Home, match, loadout, profile, settings, about, skippable drill. There is no campaign screen and no store inside the app. Landscape is the only orientation in `Info.plist`.

## Constants

Numbers sit in `strike/Core/Weapons/Data/`. Recoil is vertical rise plus an alternating lateral sign, reset after 21 ticks. Movement speeds are 70 / 93 / 40 mm per tick. Head multiplier is 24000 basis points. None of those were copied from a damage table or a movement cvar.

## Six maps, each original

The grids are in `strike/Core/Gen/MapLibrary.swift`. `MapRules` fails a map that breaks the kit: three lanes, two connectors, one vertical, 28 m sightline cap, cover density, 9 s to center, no spawn-to-spawn sight. The theme check is per map:

| Map | Principle | What the test looks for |
| --- | --- | --- |
| Langhof | Long route, short route, enclosed tunnel | Lane 0 is longer than lane 1, and the tunnel has no side leaks off the connectors |
| Ringgasse | Loop around a solid core | A ray from the west arc to the east arc at mid-height is blocked |
| Turmwerk | Stair to a plate over one lane | The top of the stair is nearer the east lane than the west lane |
| Kernhof | One close center room | Walkable cells around the center marker fit in a 6 m room |
| Bruchhalle | One lane is the raised plate | One lane contains `K` cells and two lanes stay on the ground |
| Firstgrat | Short bays for the drill | A pad and targets exist, and each bay is at most 8 cells |

No layout, landmark, name, or callout from a commercial map is used. The shapes were written for these rules. They are not traces.

Werkhof is a seventh grid, only in the Android core. The six Swift grids are unchanged. Its theme check requires windows, a door, and a balcony. The name is original. The Android menu starts this map and no other.

## Modes

Bot-Gefecht, Objekt, Freikampf (deathmatch), Schwarmnacht, Scharfschütze. Schwarmnacht uses Huscher, Klopfer, and Wälzer. Wave size is `4 + (n - 1) * 2`. Between waves the only change is a primary that XP already unlocked. There is no currency and no campaign.

## What ran here

- `swift test` in `strike/` with Swift 6.2.1 on Linux: 20 tests, 0 failures. Includes damage, movement, hitscan, A*, six maps, bot states, bomb plant/defuse, deathmatch, horde plan, horde determinism, save migration, and the golden trace.
- SwiftLint 0.57.1 Linux binary: no violations.

## What did not run

This machine is Linux. There is no Xcode.

- `xcodebuild -project strike/LumveroStrike.xcodeproj -scheme LumveroStrike -destination 'generic/platform=iOS Simulator' build` was not run.
- No simulator launch, so no screenshots.
- 60 fps on iPhone 12, memory under 600 MB, cold launch under 3 s, and thermal behavior were not measured.
- No device test.

`strike/project.yml` and `strike/LumveroStrike.xcodeproj` are both in the tree for that Mac pass.

## License flag

Every Layer A harvest is [IDEA]. No GPL source is vendored. A later App Store release must still replace or relicense anything that is later derived from GPL. See `NOTICE.md`.
