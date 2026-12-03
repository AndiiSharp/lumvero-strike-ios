# 01 — Mechanics contract

Every number in the game lives in `strike/Core/Weapons/Data/` or `strike/Core/Sim/Tuning.swift`. This document is the contract those tables implement. If a row and a table disagree, the table is what the tests run, and this file is updated in the same change.

Units: millimetres, 60 ticks per second, angles in 1/65536 of a turn (a full turn is 65536). Damage multipliers are basis points where 10000 = ×1.

Decisions the owner left open are marked **[ASSUMPTION]** with the choice.

## 1. Clock

| Id | Rule |
| --- | --- |
| 1.1 | Simulation steps at 60 Hz. Rendering interpolates the last two snapshots and never advances rules. |
| 1.2 | Freeze lasts 240 ticks (4 s). Live lasts 5400 ticks (90 s). Resolve lasts 180 ticks (3 s). |
| 1.3 | A match is best of 9: first side to 5 round wins, or the higher score after round 9. |
| 1.4 | **[ASSUMPTION]** A 4–4 tie after round 9 stays a tie. There is no overtime. |
| 1.5 | The match seed is a `UInt64` stored on the profile. Bot rolls, pellet directions, and grenade scatter read a PCG32 stream and nothing else. |
| 1.6 | While the app is in the background the tick does not run. |

## 2. Round flow

| Id | Rule |
| --- | --- |
| 2.1 | Phases are `freeze`, `live`, `resolve`, then the next round or the match summary. |
| 2.2 | **[ASSUMPTION]** Freeze allows look and blocks move, fire, reload, and use. |
| 2.3 | Resolve locks everyone, shows the round winner, then resets bodies. |
| 2.4 | Bot-Gefecht (team deathmatch, 4v4): the side with more kills in the round takes the round. **[ASSUMPTION]** Eight kills on one side ends the live phase early. A kill tie gives the round to neither side. |
| 2.11 | Freikampf is deathmatch: up to eight actors, each hostile to every other, no teams. The actor with the most kills takes the round. Respawn matches Bot-Gefecht. There is no story campaign and no mission chain. |
| 2.12 | Schwarmnacht is a wave survival mode. There is no currency. Between waves the player may switch to a primary already unlocked by XP. See section 19. |
| 2.5 | **[ASSUMPTION]** Bot-Gefecht respawns a dead actor after 120 ticks (2 s) on that team’s spawn set. Objekt does not respawn until the round resets. |
| 2.6 | Objekt: two sites, one bomb. Plant takes 180 ticks (3 s). Defuse takes 300 ticks (5 s). Fuse runs 2100 ticks (35 s) after a completed plant. |
| 2.7 | **[ASSUMPTION]** Round 0 Nordlicht attacks. The attacking side swaps every round. |
| 2.8 | Attackers win by detonation or by eliminating every defender. Defenders win by defuse, by eliminating every attacker, or when the live clock hits zero with no live bomb. |
| 2.9 | A plant or defuse channel cancels when the actor takes damage, dies, or leaves the site radius (1400 mm). |
| 2.10 | Scharfschütze is one live clock on the range map. Targets are dummies. They do not shoot. The score is hits. There is no round point. |

## 3. Body

| Id | Rule |
| --- | --- |
| 3.1 | Health starts at 100. There is no regeneration. |
| 3.2 | **[ASSUMPTION]** Armor starts at 40 and caps at 50. |
| 3.3 | Zones, by height on the capsule: the top 22% is head, the next 48% is torso, the bottom 30% is limbs. |
| 3.4 | Multipliers: head 24000, torso 10000, limbs 7500, applied as `damage * mult / 10000`. |
| 3.5 | Armor absorbs 40% of a hit and only from the front hemisphere, and **[ASSUMPTION]** only on torso and limbs. Head shots ignore armor. Absorbed points come out of the armor pool first; leftover armor shortfall is dealt as health damage. |
| 3.6 | Front means the shot’s horizontal direction opposes the victim’s facing (dot < 0) inside the forward half. |
| 3.7 | One bandage per round. **[ASSUMPTION]** It restores 40 health, channels for 48 ticks (0.8 s), and cancels if the actor takes damage. It cannot raise health above 100. |
| 3.8 | At 0 health the actor is dead, drops no pickup, and (in Bot-Gefecht) waits for the respawn timer. |

## 4. Capsule and movement

| Id | Rule |
| --- | --- |
| 4.1 | The player is a capsule, not a SceneKit physics body. Radius 320 mm. Standing height 1720 mm, eye 1560 mm. Crouch height 1100 mm, eye 980 mm. |
| 4.2 | Walk 4200 mm/s, sprint 5600 mm/s, crouch 2400 mm/s. Per tick those are 70, 93, and 40 mm before acceleration. |
| 4.3 | **[ASSUMPTION]** Wish speed is approached by adding 40% of the gap each tick, and bleed-off without input is 55% of speed each tick, so a stick release stops inside a few steps. |
| 4.4 | Auto-sprint when the stick magnitude is at least 700/1000, and not while crouched or aiming down sights. |
| 4.5 | There is no jump, no dive, and no bunny-hop. Air time does not exist. Feet snap to the walkable floor. |
| 4.6 | Step height is 450 mm. A riser taller than that is a wall. |
| 4.7 | Anlehnen: while horizontal speed is under 200 mm/s, a lean value from −1000 to 1000 shifts the body 280 mm sideways over 6 ticks. The shift is collision-checked. A blocked lean stays at the last legal offset. |
| 4.8 | Pitch is clamped to ±85 degrees (±15481 raw units). Yaw is free. |
| 4.9 | Collision is a circle against the tile grid, axis-separated, then a floor snap. |

## 5. Camera

| Id | Rule |
| --- | --- |
| 5.1 | Base field of view is 78 degrees. Settings may set 68 to 100. |
| 5.2 | No view bob. |
| 5.3 | Weapon sway is render-only, at most 1.2 degrees, and is disabled by reduced motion. It does not move the sim ray. |

## 6. Weapons

Twelve weapons. The trigger switches on class, never on name. Names are original.

| Id | Name | Class | Caliber or role |
| --- | --- | --- | --- |
| 6.1 | Kante | knife | melee |
| 6.2 | Zunder | pistol | 9x19 |
| 6.3 | Raspel | SMG | 9x19 |
| 6.4 | Taktelle | SMG | 9x19 |
| 6.5 | Leiste | AR | 5.56 |
| 6.6 | Grat | AR | 5.56 |
| 6.7 | Saeule | AR | 5.56 |
| 6.8 | Lot | DMR | 7.62 **[ASSUMPTION]** the DMR class needs a caliber; 7.62 is named only in data and on the About screen |
| 6.9 | Keil | shotgun | 12-gauge class, no brand |
| 6.10 | Wurfkern | grenade | frag |
| 6.11 | Blitzkapsel | grenade | flash |
| 6.12 | Nebelmarke | utility | smoke |

Shared firing rules:

| Id | Rule |
| --- | --- |
| 6.13 | Hitscan for knife, pistol, SMG, AR, DMR, and shotgun pellets. Projectiles only for Wurfkern, Blitzkapsel, and Nebelmarke. |
| 6.14 | Recoil is a vertical rise plus a lateral pivot whose sign alternates every shot of the burst. The shot index returns to 0 after 21 ticks (0.35 s) without a shot. Recovery eases the kick back each tick the weapon is idle. |
| 6.15 | The first shot of a burst uses that weapon’s first-shot scale, which is lower than the sustain kick on the rifles and SMGs. |
| 6.16 | Aiming down sights tightens spread and takes the weapon’s ADS tick count. Spread and ADS do not stack with a second recoil model. |
| 6.17 | Falloff is linear between the weapon’s start and end distance, and never drops below that weapon’s minimum fraction. |
| 6.18 | Knife range is 1700 mm, 55 damage, 28 ticks between swings. |
| 6.19 | Shotgun fires 8 pellets. Reload is per shell. |
| 6.20 | **[ASSUMPTION]** Every actor spawns with Kante, the preset pistol (Zunder until another sidearm exists; Zunder is the only pistol), the preset primary, one Wurfkern, one Blitzkapsel, and one Nebelmarke. Grenades are not purchased. They come back at the next round, not on respawn. |
| 6.21 | Leiste is the vertical-slice rifle: 22 damage, 6 ticks between shots, 30-round magazine, 90 reserve, 108-tick reload, ADS in 14 ticks. |

Per-weapon integers are only in `WeaponTable.swift`. Tests check the twelve identities differ in at least two of: interval, vertical kick, lateral kick, ADS ticks, reload ticks, pellet count.

## 7. Grenades and smoke

| Id | Rule |
| --- | --- |
| 7.1 | Throw speed 14000 mm/s plus a small upward component. Gravity is 11000 mm/s². |
| 7.2 | Wurfkern fuse 90 ticks, radius 4500 mm, 90 damage at the center falling to 12 at the edge. |
| 7.3 | Blitzkapsel fuse 70 ticks, radius 8000 mm, no health damage. A bot inside the radius and facing the burst is flashed up to 150 ticks, scaled down by distance. |
| 7.4 | Nebelmarke fuse 50 ticks, smoke radius 3500 mm, lasts 720 ticks, blocks vision rays. |
| 7.5 | Grenade arc uses the same fixed-point integrator as movement so a seed replays the bounce-free flight. **[ASSUMPTION]** Grenades do not bounce. They detonate on fuse even in the air. |

## 8. Hitscan

| Id | Rule |
| --- | --- |
| 8.1 | The ray starts at the eye and travels along yaw and pitch after recoil and spread. |
| 8.2 | It tests actor capsules and solid tile boxes. The nearest positive hit wins. |
| 8.3 | A capsule hit records zone from the impact height. |
| 8.4 | Friendly fire is off. **[ASSUMPTION]** |
| 8.5 | The contextual fire control is a UI rule: the button is shown when any enemy capsule intersects a 6-degree half-angle cone out to 40 m. The simulation still applies a `fire` bit if a controller trigger sends one. |

## 9. Map kit

| Id | Rule |
| --- | --- |
| 9.1 | Six maps, authored as text grids in `strike/Core/Gen/MapLibrary.swift`. Names: Langhof, Ringgasse, Turmwerk, Kernhof, Bruchhalle, Firstgrat. Each one uses the same tile kit and a different principle from section 9.10. |
| 9.2 | Cell size is 2000 mm. Geometry is boxes grown from the grid. Three palettes: ink `#101114`, bone `#E8E4DA`, and a team tint (cold `#4C7FA8` or hazard `#E2571E`) used as a floor stripe, not as a faction flag. |
| 9.3 | Each map declares exactly three lane polylines, exactly two connector polylines, and exactly one vertical element (a ramp run up to a catwalk). |
| 9.4 | Sightline cap: no two walkable sample points more than 28000 mm apart have a clear eye-height ray. |
| 9.5 | Cover density: number of cover boxes ≥ walkable area in m² / 8. A cover box is a crate or a low wall that stops a crouched body. |
| 9.6 | Each team’s nearest spawn reaches the center cell along the waypoint graph in ≤ 9 s at sprint speed (path length ≤ 50400 mm). |
| 9.7 | No spawn cell has eye-height sight of an opposing spawn cell. |
| 9.8 | Doors block movement and sight until `use`, then stay open 480 ticks. |
| 9.9 | **[ASSUMPTION]** Extra pilasters are grown on wall faces that border open floor so density is met without sealing a lane. The generator is deterministic and part of the map, not a random dressing pass. |

### 9.10 Map principles

These are abstract rules learned from public talk about why small arena maps play well. They are not a reconstruction of any published layout, landmark, name, or callout. No commercial map is traced.

| Principle | Rule we build to | Map |
| --- | --- | --- |
| Long, short, and tunnel | Three spawn-to-spawn routes. One is the longest polyline, one is strictly shorter, one is enclosed (opens only at the two connectors). Each bomb site is touched by two routes. | Langhof |
| Tight loop | A ring of walkable cells around a solid core. The core blocks the diameter. Three arcs are the lanes. Two crossings are the connectors. Fights meet where the arcs join. | Ringgasse |
| Vertical tower | A stair (the one vertical element) reaches a plate that sees only one ground lane, not both spawn rooms. | Turmwerk |
| Mid control, close quarters | Every lane touches one center room, and that room is at most 6 m across, so the fight is about the room rather than a long angle. | Kernhof |
| Split level | One of the three lanes is the raised plate. A ground connector and the ramp are the two links between heights. | Bruchhalle |
| Bay range | A spine with three short side bays. Each bay is its own lane. Stations for the tutorial sit in the bays. Sightlines die at the bay mouth. | Firstgrat |
| Yard | Three 4–6 m lanes, two cross streets, and a mid plaza. Structures are 2.6 m or 3.2 m. Windows are a sill plus a header, and the hole is open to both the grid sight test and hitscan. A ramp climbs to a balcony. | Werkhof |

### 9.11 Werkhof

Added for the Android slice. The six grids above stay as they are. Werkhof is the only map the Android menu starts.

| Id | Rule |
| --- | --- |
| 9.11.1 | The grid lives in `android/core/.../gen/MapLibrary.kt` as `werkhof`. Cell size stays 2000 mm. |
| 9.11.2 | `H` compiles to two blocking boxes: sill 0–1050 mm and header 2150–3000 mm. Standing eye (1560 mm) clears the hole. Crouch eye (980 mm) does not. The renderer draws those two boxes. The 28 m grid test treats `H` as open, so a window cannot hide a long lane. |
| 9.11.3 | `M` is one solid box, 2600 mm tall. It blocks movement, hitscan, and the grid sight test. |
| 9.11.4 | Columns 17 and 18, rows 13 down to 7, are `1`–`6` then `K`, so the ramp is 4 m wide. Floor steps are 400 mm. The balcony is the `K` cells at 2400 mm. Column 16 beside it is a 1 m parapet. |
| 9.11.5 | Werkhof does not grow pilasters. **[ASSUMPTION]** Collision is the authored boxes, so a shot and a foot meet the same shape the renderer draws. The six older maps still grow pilasters. |
| 9.11.6 | Raw name `werkhof` is 7 characters, so the PCG sequence is 8, the same index Langhof uses. The golden trace is seed 42, tier 3, human false, Bot-Gefecht, 360 ticks, hash `15149541577533134095` (`0xd23dfbcc8edf950f`). Langhof's hash is unchanged. |

## 10. Navigation

| Id | Rule |
| --- | --- |
| 10.1 | One waypoint at the center of each walkable cell. Edges join 4-neighbors whose floor delta is ≤ step height, plus the ramp cells that make the vertical element. |
| 10.2 | Path search is A* with octile-free cardinal cost equal to cell size, and a corner-cut ban (no diagonal moves). |
| 10.3 | A blocked door removes its edges until the door opens. |

## 11. Bots

| Id | Rule |
| --- | --- |
| 11.1 | States: patrol, investigate, engage, flank, retreat, reload, plant. |
| 11.2 | Vision is a 110-degree cone plus a raycast. Smoke and walls block the ray. Flash zeros vision for the flash timer. |
| 11.3 | A shot is heard inside the tier hearing radius. Footsteps are heard at half that radius. |
| 11.4 | Tiers set reaction ticks, aim-error half-angle, hearing radius, flank chance, and burst length. Values live in `DifficultyTable.swift`. |
| 11.5 | Tier 1 is a gallery: long reaction, wide error, short hearing, almost no flanks, long messy bursts. Tier 5 pre-aims along the next corridor before it has line of sight and keeps bursts short. |
| 11.6 | Low tiers miss on purpose because their error cone is wider than a standing capsule at mid range. The aim roll is still seeded. |
| 11.7 | Retreat under 35 health when the tier is 2 or higher and an enemy was seen recently. Reload on an empty magazine, or under a quarter magazine when no enemy is visible. |
| 11.8 | Plant is chosen only for the attacking side, on a site, with no visible enemy inside 6 m. Defenders who see a planted bomb path to it and hold `use` (the plant state doubles as defuse). **[ASSUMPTION]** Defuse uses the plant state so the state list stays the seven required names. |
| 11.9 | Difficulty is a match setting, 1...5, default 2. |

### Tier table

| Tier | Reaction ticks | Error half-angle (raw) | Hearing mm | Flank chance / 100 | Burst shots |
| --- | --- | --- | --- | --- | --- |
| 1 | 28 | 1800 | 6000 | 5 | 12 |
| 2 | 20 | 1100 | 10000 | 15 | 8 |
| 3 | 14 | 640 | 14000 | 30 | 6 |
| 4 | 9 | 320 | 18000 | 45 | 4 |
| 5 | 5 | 120 | 24000 | 65 | 3 |

## 12. Tutorial

| Id | Rule |
| --- | --- |
| 12.1 | Four stations on Firstgrat: look, move, shoot, peek. |
| 12.2 | Look completes when yaw travels 90 degrees. Move completes on reaching a marked pad. Shoot completes after three hits. Peek completes with a hit while lean magnitude is at least 500. |
| 12.3 | The tutorial is skippable and is not required to start Bot-Gefecht. |

## 13. Progression

| Id | Rule |
| --- | --- |
| 13.1 | XP only. No currency, crate, or pack. |
| 13.2 | **[ASSUMPTION]** Kill 120 XP, round win 300, plant 150, defuse 180. Weapon XP is health damage dealt with that weapon, divided by 10. |
| 13.3 | Ranks at 0, 400, 1000, 2000, 3500, 5500, 8000, 11000, 15000, 20000 XP. Names, in order: Anwärter, Läufer, Späher, Schütze, Kanten, Markeur, Riegel, Lotse, First, Nordmark. |
| 13.4 | A weapon levels every 200 weapon XP, cap 8. Attachments unlock at levels 2, 4, and 6. Camos unlock at 3 and 7. |
| 13.5 | Attachments, all invented: Dämpfer (quieter noise radius), Stütze (less vertical kick), Glas (faster ADS), Kasten (larger magazine). They do not change the recoil’s alternating-sign rule. |
| 13.6 | Camos are tints on the weapon boxes: Frost, Ember, Bone, Hazard. No gameplay effect. |
| 13.7 | Three loadout presets. A preset stores primary, camo, and two attachments. Zunder, Kante, both grenades, and Nebelmarke are always carried. |
| 13.8 | **[ASSUMPTION]** Leiste, Zunder, Kante, and both grenades plus smoke are available at XP 0. Other primaries unlock at weapon-independent XP gates in `UnlockTable.swift` (Raspel 200, Taktelle 600, Grat 1000, Saeule 1600, Lot 2400, Keil 800). |

## 14. Settings

| Id | Rule |
| --- | --- |
| 14.1 | Look sensitivity is a curve: linear, mild, or strong, applied to the right-drag delta before it becomes yaw. |
| 14.2 | Field of view 68...100, default 78. |
| 14.3 | Gyro optional, off by default. When on, it adds to look and never fires. |
| 14.4 | Aim-assist tiers 0...3. Tier 0 is off. Tiers 1...3, inside 25 m and inside a 3/5/7 degree cone, pull the next look delta 8/14/20 percent toward the target and do not turn the crosshair by themselves. |
| 14.5 | Haptics toggle. Pulses exist only for fire, hit marker, reload complete, grenade throw, and round end. |
| 14.6 | Colorblind palettes recolor team tints: default, deuteranopia, protanopia, tritanopia. The hexes live in `PaletteTable.swift` and are not a faction’s real-world colors. |
| 14.7 | Reduced motion disables sway and shortens UI transitions to a cut. |
| 14.8 | Subtitles render bot callout ids. The strings are in the catalog. |
| 14.9 | Left-hand mirror swaps the stick and the look surface. |

## 15. Teams and presentation

| Id | Rule |
| --- | --- |
| 15.1 | Nordlicht uses the cold tint and an angular shoulder wedge. Südwall uses the warm tint and a round shoulder disc. Emblems are geometry, not insignia. |
| 15.2 | Characters are flat boxes with a cel outline (a slightly larger unlit black shell). The world has no cel outline. |
| 15.3 | Shadows are a blob under each actor. No dynamic lights that cast shadows. No PBR materials. |
| 15.4 | UI copy is German, with English in the same catalog. The About screen is the only place that mentions 5.56, 9x19, 7.62, SMG, or DMR in a sentence. |

## 16. Audio

| Id | Rule |
| --- | --- |
| 16.1 | Every sound is synthesized. No sample files. |
| 16.2 | Each weapon class has a noise-and-filter recipe: duration, cutoff, decay. The recipes differ. |
| 16.3 | Footsteps pick a recipe from the surface under the capsule (stone, metal, wood). |
| 16.4 | The mixer is quiet during freeze and ducks under the round-end tone. |

## 17. Saves

| Id | Rule |
| --- | --- |
| 17.1 | Schema version starts at 1. A missing or 0 version migrates to 1 by filling defaults, including a new random seed if none is stored. |
| 17.2 | A version greater than the build understands is refused. The previous file is left untouched. |
| 17.3 | SwiftData stores one envelope row (version + JSON). Migration logic is in Core and is what the tests call. |

## 18. Out of bounds

No network, no account, no purchase, no analytics, no ads, no Game Center, no tracking prompt, and no story campaign. Opponents are bots or the Schwarmnacht horde.

## 19. Schwarmnacht

Original creatures. Huscher is a low wedge, fast and fragile. Klopfer is a box with a heavy front plate. Wälzer is a wide roller, slow and thick. They do not use guns. They walk the same waypoint graph.

| Id | Rule |
| --- | --- |
| 19.1 | Wave `n` (starting at 1) spawns `4 + (n - 1) * 2` creatures. Hit points scale by `10000 + (n - 1) * 800` basis points. |
| 19.2 | Index `i` in the wave is a Wälzer when `i % 5 == 4`, a Klopfer when `i % 3 == 2`, otherwise a Huscher. |
| 19.3 | At most 8 creatures are alive at once. The rest wait in a seeded queue. |
| 19.4 | Spawn cells are walkable cells that touch a wall, chosen farthest from the nearest defender. A cell a defender occupies is illegal. Ties break by the PCG stream. |
| 19.5 | Creatures path with A*. If the next cell is a barricade with hit points left, they strike it instead of walking through. |
| 19.6 | Melee reaches 900 mm and deals the creature’s melee damage on its interval. |
| 19.7 | Two barricades stand on the connector midpoints, 90 hit points each. `use` beside one repairs 18, up to the cap. |
| 19.8 | When the queue and the field are empty, an intermission of 180 ticks opens. The only loadout change is the primary, and only if XP has already unlocked it. No purchase. |
| 19.9 | Clearing 5 waves wins. If every defender is dead, the horde wins. |
| 19.10 | The same seed reproduces the wave plan, the spawn cells, and the tick trace. |
