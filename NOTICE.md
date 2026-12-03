# NOTICE

Lumvero Strike is a private, non-commercial, unpublished offline game. Wolf (the owner) authorized study of GPL open-source shooters on that basis only.

## What this tree actually contains

Every Layer A harvest in `docs/00-sources.md` is level **[IDEA]**. The algorithm was read, then written again in Swift. No Layer A source file, asset, map, sound, or binary is vendored. `vendor/` holds only this policy note's sibling README. Nothing from Layer A ships inside the app bundle.

Upstream licenses, verified by fetch on 2026-11-28:

| Upstream | License verified from |
| --- | --- |
| id-Software/Quake-III-Arena | GitHub license metadata GPL-2.0 |
| ioquake/ioq3 | GitHub license metadata GPL-2.0 |
| OpenArena/engine | COPYING.txt is GPL-2.0; GitHub metadata GPL-2.0 |
| xonotic/xonotic | COPYING: game source GPL-3 or later; DarkPlaces engine GPL-2 or later |
| Unvanquished/Unvanquished | COPYING.txt plus GPL.txt (GPL-3) |
| Warsow/qfusion | README.md states GPLv2 or later |
| assaultcube/AC | source/README.txt states a zlib-like license |
| redeclipse/base | https://redeclipse.net/docs/License states ZLIB |
| KenneyNL/Starter-Kit-FPS | LICENSE.md is MIT, copyright 2025 Kenney |
| Unity-Technologies/FPSSample | LICENSE.md is the Unity Companion License |

GPL, Unity Companion, MIT, and ZLIB texts are **not** copied into this repository. Ideas are not those texts.

## GPL and a future App Store release

GPL reuse would be acceptable only while the app stays private, non-commercial, and unpublished. This tree does not copy GPL source. If a later change vendors or translates GPL code ([FILE] or a close [PORT]), or if the game is offered to other people, those parts must be replaced or relicensed before any App Store, TestFlight, or public release. The Unity Companion License is even narrower: FPSSample code must not be copied into this project at all. Only [IDEA] level notes were taken, and no Unity asset is included.

MIT and ZLIB would allow a careful file port. None was taken, so those notice obligations are not triggered by copied code. Audio in the Android shell is the CC0 Kenney set listed below. The typeface is the system font.

## No commercial-genre material

No asset, string, number, recoil table, spread table, or map layout from Call of Duty, Counter-Strike, Standoff, or Critical Ops is in this repo. Those names do not appear in the app UI. Calibers and weapon classes (5.56, 9x19, SMG, DMR) are mentioned on the About screen only.

## Presentation assets added for the Android and iOS shells

The simulation stays original. These files are presentation only.

| Item | License | Source |
| --- | --- | --- |
| `figure.obj` (from `characterMedium.fbx` in Animated Characters Survivors) | CC0, stated in that pack's `License.txt` | https://kenney.nl/assets/animated-characters-2 |
| `view-rifle.obj` | CC0 | https://opengameart.org/content/simple-low-poly-assault-rifle |
| `view-smg.obj`, `view-pistol.glb` (from that pack's OBJ, upstream compact file was named P90) | CC0 | https://opengameart.org/content/low-poly-animated-guns |
| `blaster.glb`, `blaster-repeater.glb` (shipped as `blaster.lmv`, `repeater.lmv`) and `colormap.png` | CC0, as stated in the kit README ("3D Models (CC0 licensed)") | https://github.com/KenneyNL/Starter-Kit-FPS `models/` |
| `sounds/blaster.ogg`, `blaster_repeater.ogg`, `enemy_hurt.ogg`, `enemy_destroy.ogg`, `walking.ogg`, `weapon_change.ogg` converted to wav | CC0, same Kenney kit | https://github.com/KenneyNL/Starter-Kit-FPS `sounds/` |

The kit's `LICENSE.md` is MIT and covers the Godot project code. That code is not compiled into Lumvero Strike. The bundled font is SIL OFL and is not shipped. Wall, floor, crate, cloth, skin, and sky textures under `android/app/src/main/assets/tex/` are original images generated for this project. Soldier silhouettes and the iOS viewmodel are original box assemblies, not a commercial character.

## Runtime

The app makes no network call, loads no ad or analytics SDK, and does not use Game Center or App Tracking Transparency.

## Trademark

Lumvero, Nordlicht, and Südwall are original names for this private project. Upstream engine names appear only in this notice and in `docs/`, not in the game UI.
