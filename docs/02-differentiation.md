# 02 — Differentiation

Layer B is a behaviour reference only. No asset, string, number, or map from those games is in this repo. The left column names a genre habit in plain language. The right column is what Lumvero Strike does instead. A row that would have been “the same, but ours” was rewritten until the right column is a different rule.

The genre frame that stays recognizable in three seconds is first person, a hitscan rifle, a round clock, two teams, and bots. Everything measured below is original.

| # | Genre habit | Lumvero Strike | Check |
| --- | --- | --- | --- |
| 1 | Portrait or a portrait-first phone HUD with a fixed fire button | Landscape only. Fire is drawn under the right thumb only while a capsule sits in a 6° reticle cone | Differs |
| 2 | Fire is always on screen | The touch fire control is absent until the cone test passes. A hardware trigger still works, because it is a physical control | Differs |
| 3 | Left stick and a separate sprint button | Pushing the stick past 700/1000 sprints. There is no sprint button | Differs |
| 4 | Peek is a stance key or a lean key | Anlehnen is a short horizontal drag while speed is under 200 mm/s, shifting the capsule 280 mm | Differs |
| 5 | Jump, mantle, or dive are core movement | No jump and no dive. Height comes from ramps and one catwalk | Differs |
| 6 | Bunny-hop or air-strafe keeps speed | No air time. Wish speed bleeds off at 55% per tick with the stick released | Differs |
| 7 | Sprint is a long tactical sprint with a weapon lowered for several seconds | Sprint is 5600 mm/s against a 4200 mm/s walk, and it cancels while aiming | Differs |
| 8 | Camera bob and weapon sway sell the run | No bob. Sway is at most 1.2° and is render-only. Reduced motion cuts it | Differs |
| 9 | Field of view defaults near 60° on a phone, or near 90°+ on a PC arena game | Default 78°, slider 68–100, and the sim ray does not change with sway | Differs |
| 10 | Recoil is a fixed spray path the player memorizes | Vertical rise, lateral sign flips every shot, index resets after 0.35 s idle | Differs |
| 11 | First-shot accuracy is a separate “reset timer” product feature with published milliseconds | First-shot scale is a fraction on the same kick, and the only timer is the 0.35 s index reset | Differs |
| 12 | Damage tables publish head ×4 or head ×2 with named guns | Head ×2.4, torso ×1, limbs ×0.75, and the integers live only in our table | Differs |
| 13 | Armor is a second health bar that eats every bullet | Armor takes 40% and only on the front hemisphere of torso and limbs | Differs |
| 14 | Health regenerates after a delay | No regen. One bandage per round, 40 health, 0.8 s, cancels on damage | Differs |
| 15 | A buy menu or a currency loadout between rounds | Three presets. XP unlocks attachments and camo. Grenades are free and fixed | Differs |
| 16 | Loot boxes, cases, or a premium currency | XP and ranks only. No random reward | Differs |
| 17 | Round win is first to 13, or a single 10-minute deathmatch | Freeze 4 s, live 90 s, resolve 3 s, best of 9, first to 5 | Differs |
| 18 | Bomb mode uses one site, or a published 40 s fuse and 3.2 s defuse | Two sites, plant 3 s, defuse 5 s, fuse 35 s, sides swap each round | Differs |
| 19 | Deathmatch respawns instantly | Bot-Gefecht waits 2 s. Objekt does not respawn until the round resets | Differs |
| 20 | Maps are traced from famous three-lane layouts | Six original grids (Langhof, Ringgasse, Turmwerk, Kernhof, Bruchhalle, Firstgrat) follow abstract principles in section 9.10. No landmark, name, or callout is reused | Differs |
| 21 | Cover is placed by an artist “until it feels right” | Cover count must be at least walkable m² / 8, checked in tests | Differs |
| 22 | Spawns can see each other down a long street | Spawn-to-spawn eye rays fail the test. Both spawns must reach center within 9 s | Differs |
| 23 | Art is photoreal or a stylized PBR hero pipeline | Flat boxes, hard edges, cel shell on characters only, blob shadows, no dynamic shadows | Differs |
| 24 | Teams are real units, flags, or police and army marks | Nordlicht (angular, cold) and Südwall (round, warm). Emblems are a wedge and a disc | Differs |
| 25 | Guns use brand names and real model meshes | Kante, Zunder, Raspel, Taktelle, Leiste, Grat, Saeule, Lot, Keil, Wurfkern, Blitzkapsel, Nebelmarke. Silhouettes are boxes sized per weapon | Differs |
| 26 | Audio is a recorded gun library | AVAudioEngine noise plus a filter envelope per class. No samples | Differs |
| 27 | Footsteps are one foley set | Three synthesized surfaces: stone, metal, wood | Differs |
| 28 | Bots are either aimbot-perfect or cosmetic | Five tiers. Tier 1 is a wide, slow gallery. Tier 5 pre-aims corners and bursts 3 shots | Differs |
| 29 | Bot navigation is a navmesh baked in an editor | Waypoint per walkable cell, cardinal A*, doors cut edges | Differs |
| 30 | Vision is a 360° awareness radius | 110° cone plus raycast. Smoke blocks the ray | Differs |
| 31 | Grenades bounce with a published physics material | No bounce. Fixed fuse, fixed gravity 11 m/s², detonate in the air if the fuse ends | Differs |
| 32 | Flash and smoke are the same grenade class as frag with different art | Frag damages, flash blinds bots, smoke is the utility and only blocks vision | Differs |
| 33 | Tutorial is a required first match | Four stations, skippable, and Bot-Gefecht is on the home screen immediately | Differs |
| 34 | UI language is English with a commercial game’s callout phrases | German primary, English catalog. Callouts are our ids (`contact`, `planted`, `reloading`) | Differs |
| 35 | Aim assist rotates the camera onto the target | Tiers 1–3 only scale the player’s own look delta, and only inside a short cone | Differs |
| 36 | Colorblind mode is a filter over the whole frame | Four palettes swap team tint hexes. The world stays flat shaded | Differs |
| 37 | Phone games ship a portrait virtual twin-stick copied from a console layout, including a jump button | No jump button. Left-hand mirror swaps sides. Gyro looks and never fires | Differs |
| 38 | Haptics rumble continuously while firing | One pulse on fire, hit marker, reload complete, grenade throw, and round end | Differs |
| 39 | Progression shows a weapon level bought with soft currency | Level is damage dealt / 10, every 200 points, cap 8 | Differs |
| 40 | Attachments are a stat screen of real muzzle devices | Dämpfer, Stütze, Glas, Kasten. They do not change the alternating lateral rule | Differs |
| 41 | A crosshair blooms with a copied spread equation | Spread is a seeded cone half-angle from the weapon row, tighter while aiming | Differs |
| 42 | Shotguns are a single trace with damage falloff | Keil is 8 seeded pellets, reloaded one shell at a time | Differs |
| 43 | Melee is a lunge with a lock-on | Kante is a 1.7 m hitscan with a 28-tick recovery and no lunge | Differs |
| 44 | The match client talks to a lobby, a backend, or ads | No socket, no URL, no SDK. Airplane mode is the intended network state | Differs |
| 45 | Brand colors follow a commercial title’s orange or green identity | Ink `#101114`, bone `#E8E4DA`, hazard `#E2571E`, cold `#4C7FA8`, mark is three offset chevrons | Differs |
| 46 | Deathmatch is a timed free-for-all with a buy menu | Freikampf uses the same 90 s round and personal kills. There is still no buy menu | Differs |
| 47 | Survival waves spend currency between rounds and reuse a film monster | Schwarmnacht spends nothing. Huscher, Klopfer, and Wälzer are geometric, and the next primary must already be unlocked by XP | Differs |
| 48 | A campaign strings maps into a plot | There is no campaign. Home offers matches only | Differs |

## Rows that were close, and the fix

| Close call | Why it was close | Fix applied |
| --- | --- | --- |
| DIFFERENTIATE MORE — three-lane arenas | The genre’s indoor maps are three lanes with connectors | Lanes are tagged data and tested, sightlines die at 28 m, and a cover-density floor stops an empty corridor. Layouts are new grids, not traces |
| DIFFERENTIATE MORE — hitscan rifles | A rifle that hits where you look is the genre | Identity is the recoil pair (rise, alternating yaw) plus ADS time and reload cadence, not a memorized spray |
| DIFFERENTIATE MORE — bomb plant | Two sites and a fuse are familiar | Timings are 3 / 5 / 35, sides swap every round, and defuse shares the plant state rather than a second gadget |
| DIFFERENTIATE MORE — virtual sticks | Two thumbs is how a phone shooter is held | Fire is contextual, sprint is the stick itself, lean is a stationary drag, and there is no jump |
| DIFFERENTIATE MORE — colored teams | Blue versus orange is a readable default | Shapes differ (wedge versus disc), palettes have colorblind pairs, and neither side uses a flag or a real unit |
| DIFFERENTIATE MORE — bot aim error | “Inaccuracy by difficulty” is common | Error is a seeded cone in the same angle unit as recoil, and tier 5 pre-aims the next edge before it can see |

No row above is allowed to drift back toward a copied constant. New numbers go in the tuning tables and get a line in this file.
