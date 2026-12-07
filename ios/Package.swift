// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "FootageCore",
    platforms: [.iOS(.v17), .macOS(.v13)],
    products: [
        .library(name: "FootageCore", targets: ["FootageCore"])
    ],
    targets: [
        .target(name: "FootageCore"),
        .testTarget(name: "FootageCoreTests", dependencies: ["FootageCore"])
    ]
)
