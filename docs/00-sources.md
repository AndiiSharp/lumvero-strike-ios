# 00 — Layer A sources

Fetched 2026-11-28. Stars, licenses, languages, and commit dates come from the GitHub API, a raw license file, or an upstream license page named below. Analyst scores are judgments, not fetched metrics. Nothing in this list was copied into the app.

## How a seed was resolved

The owner named eight repositories plus “current Godot and Unity FPS templates”. Two seed URLs do not exist. One seed URL redirects. The ten ranked rows are the verified repositories, not invented stand-ins.

| Seed as named | Fetch result | Ranked repository |
| --- | --- | --- |
| id-Software/Quake-III-Arena | 200 | id-Software/Quake-III-Arena |
| assaultcube/AC | 200 | assaultcube/AC |
| xonotic/xonotic | 200 | xonotic/xonotic |
| Unvanquished/Unvanquished | 200 | Unvanquished/Unvanquished |
| red-eclipse/base | HTTP 301 | redeclipse/base |
| Warsow/Warsow | HTTP 404 (also `warsow/warsow`) | Warsow/qfusion, the Warsow org engine README still titles as Warsow’s qfusion fork |
| OpenArena/openarena-engine | HTTP 404 | OpenArena/engine |
| ioquake/ioq3 | 200 | ioquake/ioq3 |
| current Godot FPS template | verified | KenneyNL/Starter-Kit-FPS (Godot 4.6, MIT, README: “basic template for a first person shooter”) |
| current Unity FPS template | verified | Unity-Technologies/FPSSample |

Checked and not ranked: `Unity-Technologies/com.unity.template.multiplayer-fps` HTTP 404. Unity’s 6.3 Hub “Multiplayer FPS” package has public docs and no public GitHub repository under that name, so it cannot fill a row that requires stars and a commit. `godotengine/godot-demo-projects` is real (MIT) but `3d/fps` returned HTTP 404 on 2026-11-28, so it is not an FPS template. `TeamForbiddenLLC/warfork-qfusion` (148 stars, HEAD `f463f408dbe3` 2026-11-27, engine README says GPLv2) is the Warsow successor and was not needed to fill the ten.

## Score rubric (1–10)

| Column | 10 means | 1 means |
| --- | --- | --- |
| Bot AI | A readable bot brain with navigation and combat goals | No bot to study |
| Movement feel | A movement model people study on purpose | Barely specified |
| Weapon handling | Data-driven timing, reload, switch | A single hitscan call |
| Hitscan / recoil | An explicit hitscan plus a recoil model | Projectiles only, no recoil |
| Map format | Modular indoor layouts we can learn from without tracing | Opaque or irrelevant |
| License | Permissive and stated in-repo | Non-free or legally narrow |
| Language | Short, readable code for an idea pass | Hard to isolate an idea |
| Recency | Default-branch commit in the last weeks | Frozen for years |

License is scored for *our* right to look and later ship an original Swift game: ZLIB/MIT 9, GPL 4 (private study only; distribution is a problem), Unity Companion 2 (Unity-bound; no code may be copied).

## Ranked ten

Higher total is “study this first for an original arena sim”, not “this is the better game”.

| Rank | Repo | Total |
| --- | --- | --- |
| 1 | redeclipse/base | 58 |
| 2 | ioquake/ioq3 | 53 |
| 3 | assaultcube/AC | 52 |
| 4 | xonotic/xonotic | 51 |
| 5 | OpenArena/engine | 51 |
| 6 | Warsow/qfusion | 49 |
| 7 | KenneyNL/Starter-Kit-FPS | 48 |
| 8 | id-Software/Quake-III-Arena | 45 |
| 9 | Unvanquished/Unvanquished | 43 |
| 10 | Unity-Technologies/FPSSample | 43 |

Tie-break is default-branch commit date (newer first).

### 1. redeclipse/base

- URL: https://github.com/redeclipse/base
- License: ZLIB. GitHub `license` is null. The project license page https://redeclipse.net/docs/License (fetched 2026-11-28) says Red Eclipse, Tesseract, and Cube Engine 2 are ZLIB and quotes the zlib terms.
- Language: C (GitHub)
- Stars: 546
- Last commit: `d71b36a43d` 2026-11-28T10:15:18Z on the default branch. `pushed_at` 2026-11-28T10:15:27Z.
- Scores: bot 5, movement 7, weapons 6, hitscan/recoil 6, map 9, license 9, language 6, recency 10.
- System harvested: maps built by repeating a small kit (wall, floor, ramp, crate) instead of unique sculpture.
- Level: [IDEA]. Our compiler is `strike/Core/Gen/` and emits boxes. No Red Eclipse map, texture, or source file.

### 2. ioquake/ioq3

- URL: https://github.com/ioquake/ioq3
- License: GPL-2.0 (GitHub metadata). It is a fork of id-Software/Quake-III-Arena.
- Language: C
- Stars: 2878
- Last commit: `52088b9eae` 2026-11-04T14:11:35Z. `pushed_at` 2026-11-04T14:14:39Z.
- Scores: bot 8, movement 7, weapons 6, hitscan/recoil 7, map 5, license 4, language 7, recency 9.
- System harvested: a simulation tick that does not share a clock with the display.
- Level: [IDEA]. `MatchSim` advances at 60 Hz. SceneKit only interpolates snapshots. No ioq3 file is vendored.

### 3. assaultcube/AC

- URL: https://github.com/assaultcube/AC
- License: zlib-like. GitHub `license` is null. `source/README.txt` says the source “uses the same license (z-lib like)” as Cube. `README.md` says “Source code is available under a zlib-like open source license.”
- Language: C
- Stars: 1103
- Last commit on default branch `master`: `13f0d8eea4` 2023-06-17T17:39:17Z (“Revert editor camera bugfix”). Repository `pushed_at` is 2026-02-20T01:36:47Z because other branches exist (`next`, `release_1.4`, and others). The date in this row is the default-branch commit, which is what “last commit” means here.
- Scores: bot 6, movement 6, weapons 6, hitscan/recoil 8, map 7, license 8, language 7, recency 4.
- System harvested: a small indoor bot that walks waypoints and switches between chase and fight at arena scale.
- Level: [IDEA]. States in `BotBrain` are the seven named by the constitution, not Cube bot names. No AssaultCube asset.

### 4. xonotic/xonotic

- URL: https://github.com/xonotic/xonotic
- License: GitHub metadata `NOASSERTION`. `COPYING` on the default branch says in-scope source is GPL-3 or later, and the DarkPlaces engine is GPL-2 or later.
- Language: Java is what GitHub detects for this superproject (build scripts). The COPYING file points at game code under `qcsrc/`. The harvested idea does not depend on either language.
- Stars: 555
- Last commit: `70aa89e8e3` 2026-11-18T12:01:45Z. `pushed_at` 2026-11-28T12:02:24Z.
- Scores: bot 7, movement 8, weapons 7, hitscan/recoil 6, map 5, license 4, language 5, recency 9.
- System harvested: weapon numbers live in a data table, and the firing function only reads that table.
- Level: [IDEA]. Tables are `strike/Core/Weapons/Data/`. No Xonotic constant is copied. Movement numbers are our own; bunny-hop is not implemented.

### 5. OpenArena/engine

- URL: https://github.com/OpenArena/engine
- License: GPL-2.0. `COPYING.txt` is the GPL-2 text. GitHub metadata GPL-2.0.
- Language: C
- Stars: 254
- Last commit: `fd74931a3cc7` 2026-10-14T12:19:59Z. `pushed_at` 2026-11-15T09:32:40Z.
- Description (API): “OpenArena modifications to the ioquake3 engine.”
- Scores: bot 8, movement 7, weapons 6, hitscan/recoil 7, map 5, license 4, language 6, recency 8.
- System harvested: bots emit a small set of discrete callout events that UI can subtitle. We do not use their strings.
- Level: [IDEA]. Callout ids are `BotCallout` in Core. German/English lines live only in the String Catalog.

### 6. Warsow/qfusion

- URL: https://github.com/Warsow/qfusion
- License: GitHub `license` is null. `README.md` heading “License (GPLv2)” says version 2 or any later version.
- Language: C++ (API)
- Stars: 81
- Last commit: `c0b4fde1a0f2` 2026-11-22T18:16:31Z. `pushed_at` 2026-11-22T18:16:40Z.
- Scores: bot 6, movement 8, weapons 6, hitscan/recoil 6, map 5, license 4, language 6, recency 8.
- System harvested: a movement trick exists only when it is an explicit action. Anything not listed (air-strafe chains, dive, bunny-hop) is absent on purpose.
- Level: [IDEA]. Our explicit actions are walk, sprint (automatic), crouch, lean, ads, fire, reload, use. No qfusion file.

### 7. KenneyNL/Starter-Kit-FPS

- URL: https://github.com/KenneyNL/Starter-Kit-FPS
- License: MIT. `LICENSE.md` begins “MIT License”, copyright 2025 Kenney. GitHub metadata MIT.
- Language: GDScript
- Stars: 1026
- Last commit: `185fd2326d74` 2026-03-12T08:56:28Z (“Upgrade to Godot 4.6”). `pushed_at` 2026-03-12T08:56:29Z.
- README: “basic template for a first person shooter in Godot 4.6” with a character controller and weapons.
- Scores: bot 3, movement 5, weapons 6, hitscan/recoil 7, map 4, license 9, language 8, recency 6.
- System harvested: a weapon is a bundle of numbers. The trigger code branches on class (hitscan, pellet, projectile), not on the weapon’s name.
- Level: [IDEA]. No Kenney model, sprite, sound, or scene is imported. Silhouettes are boxes we size in the weapon table.

### 8. id-Software/Quake-III-Arena

- URL: https://github.com/id-Software/Quake-III-Arena
- License: GPL-2.0 (GitHub metadata)
- Language: C
- Stars: 8342
- Last commit: `dbe4ddb103` 2012-01-31T19:41:34Z (“The Quake III Arena sources as originally released under the GPL license”). `pushed_at` 2024-08-02T00:20:36Z. The commit date is the one that matters; the later push did not add a newer default-branch commit in the API result.
- Scores: bot 9, movement 7, weapons 6, hitscan/recoil 7, map 5, license 4, language 6, recency 1.
- System harvested: a bot picks a goal on a navigation graph, then a separate combat layer aims. We use our own waypoint graph and A*, not the area-awareness file format.
- Level: [IDEA].

### 9. Unvanquished/Unvanquished

- URL: https://github.com/Unvanquished/Unvanquished
- License: GitHub metadata `NOASSERTION`. `COPYING.txt` says the code is under the GNU GPL and points at `GPL.txt`. `GPL.txt` is GPL version 3.
- Language: C++
- Stars: 1131
- Last commit: `39f18eb60c` 2026-11-25T05:24:31Z. `pushed_at` 2026-11-25T05:24:31Z.
- Scores: bot 7, movement 4, weapons 5, hitscan/recoil 3, map 5, license 4, language 6, recency 9.
- System harvested: on an objective map the same brain runs a different goal for the planting side and the defusing side.
- Level: [IDEA]. Objekt plant/defuse timings are in our tuning table, not copied from Unvanquished.

### 10. Unity-Technologies/FPSSample

- URL: https://github.com/Unity-Technologies/FPSSample
- License: GitHub metadata `NOASSERTION`. `LICENSE.md` is the Unity Companion License for Unity-dependent projects (copyright 2018 Unity Technologies ApS). That license does not allow copying code into this Swift app.
- Language: C#
- Stars: 5138 (API fetch 2026-11-28)
- Last commit: `c8375e7cf2` 2025-10-23T19:35:23Z. `pushed_at` 2025-10-23T19:35:23Z. The README still says the project is Unity 2018.3 and no longer actively maintained; the 2025 commit message is a housekeeping merge.
- Scores: bot 3, movement 8, weapons 7, hitscan/recoil 6, map 6, license 2, language 8, recency 3.
- System harvested: the character motor returns a pose. A different module turns that pose into a picture and plays a hit-confirm event. The motor never imports the renderer.
- Level: [IDEA]. Core does not import SceneKit. No Unity asset, package, or source file is present.

## What was not harvested

Movement speeds, recoil curves, damage tables, spread values, bot file formats, map binaries, sounds, and UI strings from every row above. Layer B commercial games were not opened and are not a file source. See `docs/02-differentiation.md`.

## License matrix

| Repo | SPDX or stated license | Ship their code? | What we did |
| --- | --- | --- | --- |
| Quake-III-Arena | GPL-2.0 | No | [IDEA] goal vs aim split |
| ioq3 | GPL-2.0 | No | [IDEA] sim/render split |
| OpenArena/engine | GPL-2.0 | No | [IDEA] callout events |
| xonotic | GPL-3+ / engine GPL-2+ | No | [IDEA] data-driven weapons |
| Unvanquished | GPL-3 code | No | [IDEA] side-specific goals |
| Warsow/qfusion | GPL-2.0-or-later (README) | No | [IDEA] explicit actions only |
| assaultcube | zlib-like (README) | Allowed, not taken | [IDEA] small-arena waypoints |
| redeclipse | ZLIB (project license page) | Allowed, not taken | [IDEA] tile kit |
| Starter-Kit-FPS | MIT | Allowed, not taken | [IDEA] weapon as a stat bundle |
| FPSSample | Unity Companion | No | [IDEA] motor vs presentation |

Private and unpublished is why a GPL *reading* was acceptable. It is not why GPL *code* may be pasted. No GPL code was pasted. A public or App Store build must still replace anything later derived from GPL. See `NOTICE.md`.
