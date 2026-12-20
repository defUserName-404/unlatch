import AppKit

MainActor.assumeIsolated { // This is the main thread; older Swift language modes do not know that.
    let app = NSApplication.shared
    let delegate = AppDelegate()
    app.delegate = delegate
    app.setActivationPolicy(.accessory) // Menu bar only: no Dock icon, no main window.
    app.run()
}
