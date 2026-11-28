// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "LumveroCore",
    products: [
        .library(name: "LumveroCore", targets: ["LumveroCore"])
    ],
    targets: [
        .target(
            name: "LumveroCore",
            path: "Core",
            swiftSettings: [.swiftLanguageMode(.v6)]
        ),
        .testTarget(
            name: "LumveroCoreTests",
            dependencies: ["LumveroCore"],
            path: "Tests",
            swiftSettings: [.swiftLanguageMode(.v6)]
        )
    ]
)
