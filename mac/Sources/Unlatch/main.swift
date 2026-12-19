import AppKit

if CommandLine.arguments.contains("--diagnose") {
    for _ in 0..<(CommandLine.arguments.last.flatMap(Int.init) ?? 5) {
        print(String(format: "locked=%@ key=%.1fs any=%.1fs", MacState.isLocked() ? "yes" : "no",
                     MacState.secondsSinceKeypress(), MacState.secondsSinceAnyInput()))
        Thread.sleep(forTimeInterval: 1)
    }
} else {
    let app = NSApplication.shared
    let delegate = AppDelegate()
    app.delegate = delegate
    app.setActivationPolicy(.accessory) // Menu bar only: no Dock icon, no main window.
    app.run()
}
