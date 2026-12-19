// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "Unlatch",
    platforms: [.macOS(.v14)],
    targets: [
        .target(name: "UnlatchCore"),
        .executableTarget(name: "Unlatch", dependencies: ["UnlatchCore"]),
        .testTarget(name: "UnlatchCoreTests", dependencies: ["UnlatchCore"]),
    ]
)
