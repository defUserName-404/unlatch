import Foundation

/// macOS 27 can take the phone's call without passing it to the app. Only a new start of the app has been seen
/// to end that. This decides when to do it: the phone is connected, yet has not called for a while.
public struct StuckLink {
    /// The phone calls at once, then at least every minute, while it is the Mac's keyboard.
    public static let quietSeconds: TimeInterval = 120
    /// Restarts in a row that brought no call: the phone may be connected for sound only, with Unlatch off.
    public static let limitWithoutCall = 2
    /// Each start uses one of the about 15 service offers that macOS 27 has until Bluetooth restarts.
    public static let limitPerBoot = 5

    /// Kept between starts of the app.
    public struct Restarts: Codable, Equatable {
        public private(set) var withoutCall = 0
        public private(set) var sinceBoot = 0
        /// Seconds since the Mac started, at the last restart. Less than that now means that it started again.
        private var uptime: TimeInterval = 0

        public init() {}

        public mutating func phoneCalled() { withoutCall = 0 }

        mutating func allow(at now: TimeInterval) -> Bool {
            if now < uptime { self = Restarts() }
            guard withoutCall < limitWithoutCall, sinceBoot < limitPerBoot else { return false }
            withoutCall += 1
            sinceBoot += 1
            uptime = now
            return true
        }
    }

    private var quietSince: TimeInterval?

    public init() {}

    /// Call regularly, with `now` in seconds since the Mac started. True means restart now, and `restarts` has
    /// counted it, so save it first.
    public mutating func shouldRestart(
        phoneConnected: Bool, linkOpen: Bool, now: TimeInterval, restarts: inout Restarts
    ) -> Bool {
        guard phoneConnected, !linkOpen else {
            quietSince = nil
            return false
        }
        let since = quietSince ?? now
        quietSince = since
        guard now - since >= Self.quietSeconds, restarts.allow(at: now) else { return false }
        quietSince = now
        return true
    }
}
