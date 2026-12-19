import AppKit
import UnlatchCore
import os
import ServiceManagement

@MainActor
final class AppDelegate: NSObject, NSApplicationDelegate, NSMenuDelegate {
    private static let pollSeconds = 0.5
    /// From the screen turning on until the password field accepts keys.
    private static let wakeSeconds = 1.5

    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "flow")
    private let link = PhoneLink()
    private let updater = Updater()
    private let code = LinkCodeStore.loadOrCreate()
    private var announced: Bool?
    private var timer: Timer?
    private var quitSignal: DispatchSourceSignal?

    private let statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    private let statusLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private let loginItem = NSMenuItem(title: "Open at Login", action: #selector(toggleLogin), keyEquivalent: "")

    func applicationDidFinishLaunching(_: Notification) {
        log.notice("Started, link code \(self.code == nil ? "unavailable" : "loaded", privacy: .public)")
        statusItem.button?.image = Mark.menuBarImage()
        statusItem.button?.setAccessibilityLabel("Unlatch")
        let menu = NSMenu()
        menu.delegate = self
        menu.addItem(statusLine)
        menu.addItem(.separator())
        menu.addItem(NSMenuItem(title: "Show Link Code…", action: #selector(showCode), keyEquivalent: ""))
        menu.addItem(loginItem)
        menu.addItem(.separator())
        menu.addItem(NSMenuItem(title: "Version \(Updater.current?.description ?? "unknown")", action: nil, keyEquivalent: ""))
        menu.addItem(NSMenuItem(title: "Check for Updates…", action: #selector(checkForUpdates), keyEquivalent: ""))
        menu.addItem(.separator())
        menu.addItem(NSMenuItem(title: "Quit Unlatch", action: #selector(NSApplication.terminate), keyEquivalent: "q"))
        menu.items.forEach { if $0.action != #selector(NSApplication.terminate) { $0.target = self } }
        statusItem.menu = menu

        link.onOpen = { [weak self] in self?.announced = nil }
        link.onLine = { [weak self] in self?.received($0) }

        showCodeOnFirstLaunch()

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
        statusItem.button?.appearsDisabled = !link.isOpen // Dimmed until the phone is connected.
        let locked = MacState.isLocked()
        guard link.isOpen, announced != locked else { return }
        announced = locked
        let message = Wire.state(locked: locked)
        log.notice("Told the phone: \(message, privacy: .public)")
        link.send(message)
    }

    /// The phone got a fingerprint and is about to type: turn the screen on, then answer.
    private func received(_ line: String) {
        guard let nonce = Wire.checkNonce(line) else { return }
        let wait = MacState.isLocked() && MacState.isScreenOff() ? Self.wakeSeconds : 0
        if MacState.isLocked() { MacState.wakeScreen() }
        DispatchQueue.main.asyncAfter(deadline: .now() + wait) { [weak self] in self?.answer(nonce) }
    }

    private func answer(_ nonce: String) {
        guard let code else { return }
        let locked = MacState.isLocked()
        log.notice("Phone asked; answered \(locked ? "locked" : "unlocked", privacy: .public)")
        link.send(Wire.reply(nonce: nonce, locked: locked, code: code))
    }

    func menuWillOpen(_: NSMenu) {
        statusLine.title = if code == nil { "No link code. Quit and reopen" }
            else if !PhoneLink.bluetoothIsOn { "Bluetooth is off" }
            else if link.isOpen { "Phone connected" }
            else { "Phone not connected" }
        loginItem.state = SMAppService.mainApp.status == .enabled ? .on : .off
    }

    private func showCodeOnFirstLaunch() {
        guard !UserDefaults.standard.bool(forKey: "codeShown") else { return }
        UserDefaults.standard.set(true, forKey: "codeShown")
        DispatchQueue.main.async { [weak self] in self?.showCode() }
    }

    @objc private func showCode() {
        NSApp.activate()
        let alert = NSAlert()
        guard let code else {
            alert.messageText = "No link code"
            alert.informativeText = "Unlatch could not save its link code. Quit it and open it again."
            alert.runModal()
            return
        }
        alert.messageText = "Link your phone"
        alert.informativeText = "In Unlatch on your phone, choose Link to your Mac, then scan this or type the code below it. Anyone with this code could pretend to be your Mac, so keep it to yourself."
        alert.accessoryView = LinkCodeView(code: code)
        alert.runModal()
    }

    @objc private func checkForUpdates() {
        Task {
            let alert = NSAlert()
            switch await updater.check() {
            case .installing: return // The new version is about to open.
            case .upToDate: alert.messageText = "Unlatch is up to date"
            case .development: alert.messageText = "This is a development build. It does not update itself."
            case .failed(let why):
                alert.messageText = "Could not update Unlatch"
                alert.informativeText = why
            }
            NSApp.activate()
            alert.runModal()
        }
    }

    @objc private func toggleLogin() {
        do {
            if SMAppService.mainApp.status == .enabled { try SMAppService.mainApp.unregister() }
            else { try SMAppService.mainApp.register() }
        } catch { NSAlert(error: error).runModal() }
    }
}
