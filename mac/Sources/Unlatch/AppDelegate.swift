import AppKit
import UnlatchCore
import os
import ServiceManagement

final class AppDelegate: NSObject, NSApplicationDelegate, NSMenuDelegate {
    private static let pollSeconds = 0.5

    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "flow")
    private let link = PhoneLink()
    private let code = LinkCodeStore.loadOrCreate()
    private var presence = Presence()
    private var screenWokenAt = -Double.infinity
    private var timer: Timer?
    private var quitSignal: DispatchSourceSignal?

    private let statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    private let statusLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private let loginItem = NSMenuItem(title: "Open at Login", action: #selector(toggleLogin), keyEquivalent: "")

    private var now: Double { ProcessInfo.processInfo.systemUptime }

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
        menu.addItem(NSMenuItem(title: "Quit Unlatch", action: #selector(NSApplication.terminate), keyEquivalent: "q"))
        menu.items.forEach { if $0.action != #selector(NSApplication.terminate) { $0.target = self } }
        statusItem.menu = menu

        link.onOpen = { [weak self] in self?.presence.linkOpened() }
        link.onLine = { [weak self] in self?.received($0) }
        NSWorkspace.shared.notificationCenter.addObserver(
            self, selector: #selector(screenWoke), name: NSWorkspace.screensDidWakeNotification, object: nil)

        showCodeOnFirstLaunch()

        signal(SIGTERM, SIG_IGN) // Handled below, so logout and updates also shut down cleanly.
        quitSignal = DispatchSource.makeSignalSource(signal: SIGTERM, queue: .main)
        quitSignal?.setEventHandler { NSApp.terminate(nil) }
        quitSignal?.resume()

        let timer = Timer(timeInterval: Self.pollSeconds, repeats: true) { [weak self] _ in self?.poll() }
        timer.tolerance = 0.1
        RunLoop.main.add(timer, forMode: .common)
        self.timer = timer
    }

    func applicationWillTerminate(_: Notification) {
        timer?.invalidate()
        link.stopListening()
    }

    private func poll() {
        let now = self.now
        // The key that wakes the screen may not be reported as a keypress, so count the wake too.
        let lastKeyAt = max(now - MacState.secondsSinceKeypress(), screenWokenAt)
        presence.observe(now: now, locked: MacState.isLocked())
        link.keepListening()
        statusItem.button?.appearsDisabled = !link.isOpen // Dimmed until the phone is connected.
        guard link.isOpen else { return }
        for message in presence.messages(now: now, lastKeyAt: lastKeyAt) {
            log.notice("Told the phone: \(message, privacy: .public)")
            link.send(message)
        }
    }

    /// Screens can wake by themselves, so only count it when a person touched something.
    @objc private func screenWoke() {
        if MacState.secondsSinceAnyInput() < 3 { screenWokenAt = now }
    }

    private func received(_ line: String) {
        guard let nonce = Wire.checkNonce(line), let code else { return }
        let locked = MacState.isLocked()
        log.notice("Phone asked; answered \(locked ? "locked" : "unlocked", privacy: .public)")
        link.send(Wire.reply(nonce: nonce, locked: locked, code: code))
    }

    func menuWillOpen(_: NSMenu) {
        statusLine.title = if code == nil { "Keychain refused access. Quit and reopen" }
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
            alert.informativeText = "macOS refused access to the keychain. Quit Unlatch and open it again."
            alert.runModal()
            return
        }
        alert.messageText = "Link your phone"
        alert.informativeText = "In Unlatch on your phone, choose Link to your Mac, then scan this or type the code below it. Anyone with this code could pretend to be your Mac, so keep it to yourself."
        alert.accessoryView = LinkCodeView(code: code)
        alert.runModal()
    }

    @objc private func toggleLogin() {
        do {
            if SMAppService.mainApp.status == .enabled { try SMAppService.mainApp.unregister() }
            else { try SMAppService.mainApp.register() }
        } catch { NSAlert(error: error).runModal() }
    }
}
