# Lumvero Strike

Offline arena shooter for iPhone. Bots only. No accounts, no network, no store.

Nordlicht and Südwall fight on six original maps: Langhof, Ringgasse, Turmwerk, Kernhof, Bruchhalle, and Firstgrat. Modes are Bot-Gefecht, Objekt, Freikampf, Schwarmnacht, and a range. There is no campaign and no currency. Weapons, maps, and bot brains are data plus a deterministic simulation in `strike/Core`. The iOS shell is SwiftUI and SceneKit.

## Layout

The repository root is the project. `docs/00-sources.md` records the open-source games that were studied. `NOTICE.md` records why GPL text was read and why none of it is in the binary. `strike/Core` never imports SceneKit or SwiftUI.

## Run the simulation tests (Linux or Mac)

Swift 6.0 or newer:

```sh
cd strike
swift test
```

The suite covers movement, damage, navigation, bot decisions, maps, saves, and a golden-file match. The same seed must reproduce that match bit for bit.

## Run the iOS app (Mac only)

Xcode 15 or newer, iOS 17 SDK:

```sh
xcodebuild -project strike/LumveroStrike.xcodeproj -scheme LumveroStrike -destination 'generic/platform=iOS Simulator' build
```

`strike/project.yml` is the XcodeGen spec for the same project. Open `strike/LumveroStrike.xcodeproj` and run the LumveroStrike scheme on an iPhone simulator in landscape.

This checkout was built on Linux. `xcodebuild` is not available here. The Mac pass is `.github/workflows/ios.yml`: it generates the Xcode project, builds for the iOS Simulator, runs the tests, and saves screenshots plus a gameplay video as the `ios-ergebnis` artifact.

## Play

Landscape, two thumbs. Left stick moves and sprints when pushed. Right drag looks. Fire appears under the right thumb only when a target sits in the reticle cone. Stationary horizontal drag leans (Anlehnen). There is no buy menu and no jump.

German is the primary UI language. English is in the same String Catalog.
