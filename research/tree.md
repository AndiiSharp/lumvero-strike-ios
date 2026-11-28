# Tree

Repository root plays the role of `/rea`. Layout after P0, with the code directories the later phases fill.

```
/rea
  CLAUDE.md                 constitution
  NOTICE.md                 GPL / private-use record
  README.md                 how to run
  .swiftlint.yml
  .gitignore
  docs/
    00-sources.md           P0 license matrix and rankings
    01-mechanics.md         P1 contract
    02-differentiation.md   P2
    03-arch.md              P3
    04-audit.md             P8
  research/
    tree.md                 this file
  vendor/
    README.md               no [FILE] harvest
  strike/
    Package.swift           Linux-testable LumveroCore
    project.yml             XcodeGen spec
    LumveroStrike.xcodeproj
    PrivacyInfo.xcprivacy
    Core/
      Sim/  AI/  Nav/  Weapons/Data/  Gen/Maps/  Progress/  Save/
    Render/  UI/  Audio/  Data/  App/
    Resources/              String Catalog, assets, store text
    Tests/                  XCTest, including the golden match
```

Core is a Swift package so `swift test` runs without Xcode. App, Render, UI, Audio, and Data import Apple frameworks and are compiled by the Xcode project.
