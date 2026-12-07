// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Footage",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "FootageCore", targets: ["FootageCore"]),
        .library(name: "FootageiOS", targets: ["FootageiOS"])
    ],
    targets: [
        .target(name: "FootageCore"),
        .target(name: "FootageiOS", dependencies: ["FootageCore"]),
        .testTarget(name: "FootageCoreTests", dependencies: ["FootageCore"])
    ]
)
