# 03 — Architecture

## 1. Modules

```
strike/Package.swift          LumveroCore, Swift tools 6, no Apple imports
strike/Core/Sim               clock, movement, combat, objectives
strike/Core/AI                senses and the seven states
strike/Core/Nav               waypoints and A*
strike/Core/Weapons/Data      every gameplay number
strike/Core/Gen               map text, compiler, validator, prop boxes
strike/Core/Progress          ranks, unlocks, loadouts
strike/Core/Save              versioned snapshot and migration
strike/Tests                  XCTest
strike/App                    SwiftUI entry, scene phase pauses the sim
strike/UI                     screens, stick, catalog lookup
strike/Render                 SceneKit from prop boxes and snapshots
strike/Audio                  AVAudioEngine from tone recipes
strike/Data                   SwiftData envelope around the Core snapshot
```

Core does not import SceneKit, UIKit, SwiftUI, SwiftData, AVFoundation, or GameController. The app target links the local package.

On Linux, `cd strike && swift test` is the acceptance suite. On macOS the same package tests run, and the app builds with:

```
xcodebuild -project strike/LumveroStrike.xcodeproj -scheme LumveroStrike -destination 'generic/platform=iOS Simulator' build
```

`strike/project.yml` is the XcodeGen description of that project. The committed `xcodeproj` is generated to match it.

## 2. Tick order

One function, `MatchSim.step`, runs these in order. Later stages see earlier writes from the same tick.

1. Record the pre-tick snapshot (interpolation source).
2. Advance phase timers. On a boundary, enter freeze, live, or resolve, and reset round bodies when leaving resolve.
3. Age flashes, smokes, reload channels, bandage channels, plant channels, respawn timers, and open doors.
4. Build senses for every bot from the world as it exists now (vision ray, hearing, objective).
5. `BotBrain.decide` for each bot. The human actor instead copies `PlayerInput`.
6. Apply aim-assist as a scale on the human look delta only.
7. Integrate look, lean, and wish velocity. Move the capsule. Snap feet. Resolve door `use`.
8. Advance reload, ADS blend, and recoil recovery. If the fire bit is set and the weapon is ready, fire.
9. Hitscan or start a grenade. Apply damage, armor, death, and bandage completion.
10. Integrate grenades and detonate fuses. Apply blast, flash, or smoke.
11. Advance plant, defuse, and bomb fuse. Resolve round win if the objective or the clock says so.
12. Write the post-tick snapshot and a short event list (hit marker, kill, callout, round end).
13. Clear one-tick events. Increment the tick index.

Bots do not see the result of a shot fired in the same tick. They see it on the next sense pass. That keeps the order stable.

## 3. Determinism

- Positions, health, and angles are integers.
- `Trig` uses integer Bhaskara sine and an integer arctangent. There is no `libm` call in the sim.
- `PCG32` is the only random source. The stream is seeded from the profile seed mixed with the round index.
- The golden test runs eight bots, seed 42, Kanalhof, Bot-Gefecht, tier 3, for 360 ticks, and compares one FNV-1a 64 of the per-tick trace. A second run in the same process must match. No wall clock is read.

## 4. Render bridge

`CompiledMap.props` is an array of axis-aligned boxes with a role (floor, wall, crate, low wall, catwalk, door) and a palette index. `MatchSnapshot` holds each actor’s feet, yaw, pitch, lean, stance, weapon id, and health. SceneKit builds nodes from those and interpolates feet and yaw with the frame alpha. The player camera uses the eye height and the settings FOV. Character nodes get a black shell 6% larger. A flat disc is the blob shadow. Thermal guard, when the app sets it, hides the shell and the decal discs first.

The player motor never creates an `SCNPhysicsBody`.

## 5. Save schema

Version 1 JSON, stored by SwiftData as the single column of `SaveEnvelope`:

| Field | Type | Meaning |
| --- | --- | --- |
| schemaVersion | Int | 1 |
| seed | UInt64 | PCG root |
| xp | Int | lifetime XP |
| kills, deaths, plants, defuses, wins | Int | profile stats |
| weaponXp | [String: Int] | keyed by weapon id |
| presets | [LoadoutPreset] × 3 | primary, camo, two attachments |
| settings | SettingsSnapshot | curves, FOV, gyro, aim assist, haptics, palette, motion, subtitles, mirror |
| tutorialDone | Bool | skip reminder |

Migration:

- Version 0 or a missing version becomes version 1. Missing numbers become 0. Missing settings become the defaults in `SettingsSnapshot.standard`. A missing seed becomes the migrator’s injected seed so the test is deterministic.
- Version 1 round-trips.
- Version 2 or higher throws `SaveError.unknownVersion` and does not write.

The iOS store calls `SaveMigration.migrate` before it replaces the envelope.

## 6. Strings and privacy

`strike/Resources/Localizable.xcstrings` is the only user-facing copy, `de` source and `en` translation. Screens ask the catalog by key. `strike/PrivacyInfo.xcprivacy` declares no tracking and no collected data. The app does not call `ATTrackingManager`, Game Center, or `URLSession`.

## 7. Test plan

| Test | Proves |
| --- | --- |
| PCG32 twice | Same seed, same stream |
| Trig quadrants | sin 90°, cos 0°, atan2 axes within 1° |
| Damage zones | Head, torso, limb, front armor, back armor, head ignores armor |
| Bandage | Heals once, cancels on damage, will not pass 100 |
| Recoil | Lateral sign flips, index resets after 21 idle ticks |
| Movement | Wall stops the capsule; a 400 mm step is climbed; a crate is not |
| Hitscan | A bot in front is hit; a wall blocks the ray |
| A* | Path around a wall; no path across a void |
| Maps | Six maps: 3 lanes, 2 connectors, 1 vertical, sightline, cover, travel, spawn privacy, plus the theme check for each principle |
| Bot states | Each of the seven states is returned for a crafted sense |
| Tiers | Tier 5 error is inside tier 1 error over a fixed seed of aim rolls |
| Weapons | 12 rows, unique names, classes present, identities differ |
| Round | Freeze blocks fire; live starts at tick 240; a scripted kill awards the round |
| Bomb | Plant completes, fuse runs, defuse wins, leaving the site cancels |
| Tutorial | Stations complete on the stated conditions and can be skipped |
| Save | v0 migrates, v1 round-trips, v9 is refused |
| Golden | Seed 42 trace hash is stable and matches the file |
| Horde | Wave size and mix scale by the table; spawn cells repeat for a seed; a short Schwarmnacht trace matches a second run |
| Deathmatch | A shot in Freikampf changes the shooter's own score, not a team pool |
| Originality | Weapon, map, and rank names avoid a ban list of commercial tokens |

UI behaviour on a simulator (stick, contextual fire, landscape) is a macOS follow-up. Linux cannot run SceneKit.

## 8. Performance targets

These are targets for a device pass, not claims about this Linux run:

- 60 fps on iPhone 12
- under 600 MB
- under 3 s cold launch
- sim paused in the background
- thermal guard drops the cel shell and decal discs first

The sim’s own budget is small: eight capsules, a few dozen boxes, one A* on a grid under a few hundred cells.

## 9. Conflict choices

| Conflict | Choice | Why |
| --- | --- | --- |
| Best of 9 tied 4–4 | Tie stands | The spec does not define overtime |
| Armor versus headshots | Head ignores armor | Otherwise ×2.4 and 40% absorb fight each other and heads stop feeling like heads |
| Defuse versus the seven state names | Defuse reuses `plant` | The constitution lists one plant state, not a separate defuse state |
| Contextual fire versus a controller | UI hides the button; the sim honors `fire` | A physical trigger has nowhere else to go |
| SwiftData versus Linux tests | Core owns JSON migration; SwiftData stores the blob | Tests cannot link SwiftData here |
| Seed URLs that 404 | Rank the verified engine repos | Inventing `Warsow/Warsow` content would break the source rule |
