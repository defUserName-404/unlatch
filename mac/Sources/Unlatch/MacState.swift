import CoreGraphics
import Foundation
import IOKit
import IOKit.pwr_mgt

/// Lock state and screen power. None of this needs any macOS permission.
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

    static func isScreenOff() -> Bool { CGDisplayIsAsleep(CGMainDisplayID()) != 0 }

    /// Turns the screen on, as moving the mouse would. A dark screen loses the first keys typed.
    static func wakeScreen() {
        var id = IOPMAssertionID(0)
        IOPMAssertionDeclareUserActivity("Unlatch is unlocking" as CFString, kIOPMUserActiveLocal, &id)
    }
}
