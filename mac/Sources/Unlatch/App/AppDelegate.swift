import AppKit
import os

/// Creates the parts, connects them, and starts and stops them with the app.
@MainActor
final class AppDelegate: NSObject, NSApplicationDelegate {
    private static let pollSeconds = 0.5

    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "app")
    private let code = LinkCodeStore.loadOrCreate()
    private let link = PhoneLink()
    private let updater = Updater()
    private lazy var flow = UnlockFlow(link: link, code: code)
    private lazy var menu = StatusMenu(link: link, updater: updater, code: code)
    private var timer: Timer?
    private var quitSignal: DispatchSourceSignal?

    func applicationDidFinishLaunching(_: Notification) {
        log.notice("Started, link code \(self.code == nil ? "unavailable" : "loaded", privacy: .public)")
        flow.start()
        menu.show()

        signal(SIGTERM, SIG_IGN) // Handled below, so logout and updates also shut down cleanly.
        quitSignal = DispatchSource.makeSignalSource(signal: SIGTERM, queue: .main)
        quitSignal?.setEventHandler { NSApp.terminate(nil) }
        quitSignal?.resume()

        let timer = Timer(timeInterval: Self.pollSeconds, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.poll() } // It runs on the main run loop, added below.
        }
        timer.tolerance = 0.1
        RunLoop.main.add(timer, forMode: .common)
        self.timer = timer
    }

    func applicationWillTerminate(_: Notification) {
        timer?.invalidate()
        link.stopListening()
    }

    private func poll() {
        link.keepListening()
        updater.checkIfDue()
        menu.refreshIcon()
        flow.reportState()
    }
}
