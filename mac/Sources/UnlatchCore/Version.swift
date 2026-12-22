import Foundation

/// A version like 1.2.3. Must behave like android/.../protocol/Version.kt.
public struct Version: Comparable, CustomStringConvertible, Sendable {
    private let parts: [Int]

    /// Nil for anything but three numbers. A suffix such as "-test" is dropped.
    public init?(_ text: String) {
        let number = text.trimmingCharacters(in: .whitespacesAndNewlines).split(separator: "-", omittingEmptySubsequences: false)[0]
        let parts = number.split(separator: ".", omittingEmptySubsequences: false).map { Int($0) }
        guard parts.count == 3, !parts.contains(where: { $0 == nil || $0! < 0 }) else { return nil }
        self.parts = parts.compactMap { $0 }
    }

    public var isDevelopment: Bool { parts == [0, 0, 0] }
    /// Whether two apps with these versions can work together. A new first number means that the apps no
    /// longer understand each other, so raise it only for that. Development builds work with everything.
    public func worksWith(_ other: Version) -> Bool {
        parts[0] == other.parts[0] || isDevelopment || other.isDevelopment
    }
    public var description: String { parts.map(String.init).joined(separator: ".") }
    public static func < (a: Version, b: Version) -> Bool { a.parts.lexicographicallyPrecedes(b.parts) }
}
