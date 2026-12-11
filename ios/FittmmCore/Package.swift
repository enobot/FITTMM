// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "FittmmCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "FittmmCore", targets: ["FittmmCore"])],
    targets: [
        .target(name: "FittmmCore"),
        .testTarget(name: "FittmmCoreTests", dependencies: ["FittmmCore"])
    ]
)
