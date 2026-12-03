# Third-party presentation files

Weapon viewmodels are CC0 meshes, renamed to generic files. Quaternius's site now publishes a Quaternius Asset License (not CC0) and the Drive download was quota-blocked, so those packs were not used.

| Path | What | License | Source |
| --- | --- | --- | --- |
| `android/app/src/main/assets/models/view-rifle.obj` | Rifle viewmodel | CC0 | https://opengameart.org/content/simple-low-poly-assault-rifle |
| `android/app/src/main/assets/models/view-smg.obj` | Compact SMG viewmodel. The upstream file was named `P90.obj`. | CC0 | https://opengameart.org/content/low-poly-animated-guns |
| `android/app/src/main/assets/models/view-pistol.glb` | Pistol viewmodel, converted from that pack's `Pistol.obj` into glTF 2.0 | CC0 | https://opengameart.org/content/low-poly-animated-guns |
| `android/app/src/main/assets/models/figure.lfig` | Skinned enemy poses baked from `characterMedium.fbx` plus the pack's Idle and Run clips. Arms on the standing pose are rotated forward in the baker. | CC0 | https://kenney.nl/assets/animated-characters-2 (License.txt: Creative Commons Zero) |

The match rules, maps, and weapon numbers are original. These files are only how the game looks and sounds.

| Path | What | License | Source |
| --- | --- | --- | --- |
| `android/app/src/main/assets/models/blaster.lmv` | Pistol-class viewmodel mesh, converted from `blaster.glb` | CC0 | https://github.com/KenneyNL/Starter-Kit-FPS/tree/main/models |
| `android/app/src/main/assets/models/repeater.lmv` | Rifle-class viewmodel mesh, converted from `blaster-repeater.glb` | CC0 | https://github.com/KenneyNL/Starter-Kit-FPS/tree/main/models |
| `android/app/src/main/assets/models/colormap.png` | Atlas used by those two meshes | CC0 | https://github.com/KenneyNL/Starter-Kit-FPS/tree/main/models/Textures |
| `android/app/src/main/assets/audio/*.wav` | Gunshot, hurt, boom, step, reload, converted from the kit's ogg files | CC0 | https://github.com/KenneyNL/Starter-Kit-FPS/tree/main/sounds |

Kenney marks the models in that repository CC0 in the README. The repository license file is MIT and applies to the Godot scripts. Those scripts are not part of this app. The Lilita font in that repository is SIL OFL and is not included.

`android/app/src/main/assets/tex/*.png` and the iOS `ArenaArt` images are original.

No Counter-Strike, Call of Duty, or other commercial asset, name, map, or UI is included.
