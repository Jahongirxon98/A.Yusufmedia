// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "AYCore",
    platforms: [.iOS(.v17), .macOS(.v13)],
    products: [.library(name: "AYCore", targets: ["AYCore"])],
    targets: [
        .target(name: "AYCore"),
        .testTarget(name: "AYCoreTests", dependencies: ["AYCore"]),
    ]
)
