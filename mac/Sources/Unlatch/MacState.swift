import CoreGraphics
import Foundation
import IOKit

/// Reads lock state and keypress times. None of this needs Accessibility or Input Monitoring, and
/// it never sees which key was pressed.
enum MacState {
    /// Read fresh every time. If it cannot be read, report "not locked", so the phone types nothing.
    static func isLocked() -> Bool {
        let root = IORegistryGetRootEntry(kIOMainPortDefault)
        defer { IOObjectRelease(root) }
        let value = IORegistryEntryCreateCFProperty(root, "IOConsoleLocked" as CFString, kCFAllocatorDefault, 0)
        guard (value?.takeRetainedValue() as? Bool) == true else { return false }
        // With fast user switching, only the account on screen may answer.
        let session = CGSessionCopyCurrentDictionary() as? [String: Any]
        return session?[kCGSessionOnConsoleKey as String] as? Bool == true
    }

    static func secondsSinceKeypress() -> Double {
        CGEventSource.secondsSinceLastEventType(.hidSystemState, eventType: .keyDown)
    }

    static func secondsSinceAnyInput() -> Double {
        CGEventSource.secondsSinceLastEventType(.hidSystemState, eventType: CGEventType(rawValue: ~0)!)
    }
}
