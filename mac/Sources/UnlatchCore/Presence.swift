import Foundation

/// Decides what to tell the phone, from the lock state and the time of the last keypress.
public struct Presence {
    static let freshSeconds = 15.0
    /// Ctrl+Cmd+Q locks the Mac and is itself a keypress. Without this gap, locking the Mac just
    /// after unlocking the phone would unlock it again at once.
    static let ignoreAfterLock = 1.5
    static let minGap = 1.0
    /// Keypress times are computed from an age, so the same press can differ by a few milliseconds.
    static let jitter = 0.2

    private var locked = false
    private var lockedAt = 0.0
    private var announced: Bool?
    private var lastKeySent = -Double.infinity
    private var lastSentAt = -Double.infinity

    public init() {}

    /// Call on every poll, linked or not, so lock times stay right.
    public mutating func observe(now: Double, locked isLocked: Bool) {
        if isLocked && !locked { lockedAt = now }
        locked = isLocked
    }

    /// A new link knows nothing yet: repeat the state, and any keypress that is still fresh.
    public mutating func linkOpened() {
        announced = nil
        lastKeySent = -.infinity
        lastSentAt = -.infinity
    }

    public mutating func messages(now: Double, lastKeyAt: Double) -> [String] {
        var out: [String] = []
        if announced != locked {
            announced = locked
            out.append(Wire.state(locked: locked))
        }
        if wants(now: now, lastKeyAt: lastKeyAt), lastKeyAt > lastKeySent + Self.jitter, now - lastSentAt >= Self.minGap {
            lastKeySent = lastKeyAt
            lastSentAt = now
            out.append(Wire.want)
        }
        return out
    }

    /// True while someone has just pressed a key on the locked Mac.
    public func wants(now: Double, lastKeyAt: Double) -> Bool {
        locked && lastKeyAt > lockedAt + Self.ignoreAfterLock && now - lastKeyAt <= Self.freshSeconds
    }
}
