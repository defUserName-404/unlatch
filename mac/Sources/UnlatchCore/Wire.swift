import Foundation

/// Text lines exchanged with the phone. Must match android/.../protocol/MacMessage.kt.
public enum Wire {
    public static func state(locked: Bool) -> String { "STATE \(word(locked))" }
    /// Not signed, so the phone must only use it as a reason to look for an update.
    public static func version(_ version: Version) -> String { "VERSION \(version)" }
    public static func reply(nonce: String, locked: Bool, code: String) -> String {
        "REPLY \(nonce) \(word(locked)) \(LinkCode.sign(nonce: nonce, locked: locked, code: code))"
    }

    /// The nonce in a "CHECK <nonce>" line, or nil for anything else.
    public static func checkNonce(_ line: String) -> String? {
        let parts = line.split(separator: " ", omittingEmptySubsequences: false)
        guard parts.count == 2, parts[0] == "CHECK", !parts[1].isEmpty else { return nil }
        return String(parts[1])
    }

    /// The version in a "VERSION 1.2.3" line, or nil for anything else. Phone apps up to 1.1.0 do not send it.
    public static func phoneVersion(_ line: String) -> Version? {
        let parts = line.split(separator: " ", omittingEmptySubsequences: false)
        guard parts.count == 2, parts[0] == "VERSION" else { return nil }
        return Version(String(parts[1]))
    }

    private static func word(_ locked: Bool) -> String { locked ? "LOCKED" : "UNLOCKED" }
}

/// Bluetooth delivers arbitrary chunks; this turns them back into lines.
public struct LineBuffer {
    private static let limit = 1024
    private var pending = Data()
    public init() {}

    public mutating func append(_ data: Data) -> [String] {
        pending.append(data)
        var lines: [String] = []
        while let end = pending.firstIndex(of: 0x0A) {
            lines.append(String(decoding: pending[pending.startIndex..<end], as: UTF8.self))
            pending = Data(pending[(end + 1)...])
        }
        if pending.count > Self.limit { pending.removeAll() }
        return lines
    }
}
