// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Footage",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "FootageCore", targets: ["FootageCore"]),
        .library(name: "FootageiOS", targets: ["FootageiOS"])
    ],
    dependencies: [
        .package(url: "https://github.com/google-ai-edge/LiteRT-Swift", from: "2.4.1")
    ],
    targets: [
        .target(name: "FootageCore"),
        .target(
            name: "FootageiOS",
            dependencies: [
                "FootageCore",
                .product(name: "TensorFlowLite", package: "litert-swift", condition: .when(platforms: [.iOS]))
            ]
        ),
        .testTarget(name: "FootageCoreTests", dependencies: ["FootageCore"])
    ]
)
