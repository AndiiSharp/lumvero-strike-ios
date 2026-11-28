# NOTICE

Lumvero Strike is an original offline game. It is meant to be sold and published, including on the App Store. No GPL-licensed source, asset, map, sound, or binary is included in this tree or in the app.

Wolf (the owner) authorized study of GPL open-source shooters. That study produced notes only.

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

## License and a commercial release

This repository does not copy GPL source, and it does not translate GPL source into Swift. A commercial App Store release stays inside that boundary. If a later change vendors or closely translates GPL code ([FILE] or a close [PORT]), those parts have to be replaced before they ship. The Unity Companion License is narrower: FPSSample code must not be copied into this project at all. Only [IDEA] level notes were taken, and no Unity asset is included.

MIT and ZLIB would allow a careful file port. None was taken, so those notice obligations are not triggered by copied code. Kenney's Starter Kit FPS also contains CC0 art; none of that art is in this repo. All meshes are procedural boxes generated at runtime. All audio is synthesized. The typeface is the system font.

## No commercial-genre material

No asset, string, number, recoil table, spread table, or map layout from Call of Duty, Counter-Strike, Standoff, or Critical Ops is in this repo. Those names do not appear in the app UI. Calibers and weapon classes (5.56, 9x19, SMG, DMR) are mentioned on the About screen only.

## Runtime

The app makes no network call, loads no ad or analytics SDK, and does not use Game Center or App Tracking Transparency.

## Trademark

Lumvero, Nordlicht, and Südwall are original names. Upstream engine names appear only in this notice and in `docs/`, not in the game UI.
