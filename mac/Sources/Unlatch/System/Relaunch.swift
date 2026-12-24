import AppKit

/// Quits, then opens `app`. Waiting for this copy to quit lets the new one take over the Bluetooth service.
@MainActor
func relaunch(_ app: URL) {
    // macOS lists an app as running for a moment after it has quit, and then refuses to open it.
    let script = """
        while kill -0 \(ProcessInfo.processInfo.processIdentifier) 2>/dev/null; do sleep 0.2; done
        for _ in 1 2 3 4 5 6 7 8 9 10; do sleep 1; open "$0" && exit; done
        """
    _ = try? Process.run(URL(filePath: "/bin/sh"), arguments: ["-c", script, app.path])
    NSApp.terminate(nil)
}
