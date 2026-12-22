import AppKit
import ServiceManagement

/// The menu bar icon, its menu, and the messages opened from it.
@MainActor
final class StatusMenu: NSObject, NSMenuDelegate {
    private let link: PhoneLink
    private let flow: UnlockFlow
    private let updater: Updater
    private let code: String?

    private let statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    private let statusLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private let updateItem = NSMenuItem(title: "", action: #selector(checkForUpdates), keyEquivalent: "")
    private let progress = ProgressWindow()
    private let loginItem = NSMenuItem(title: "Open at Login", action: #selector(toggleLogin), keyEquivalent: "")

    init(link: PhoneLink, flow: UnlockFlow, updater: Updater, code: String?) {
        self.link = link
        self.flow = flow
        self.updater = updater
        self.code = code
    }

    func show() {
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
        menu.addItem(updateItem)
        menu.addItem(.separator())
        menu.addItem(NSMenuItem(title: "Quit Unlatch", action: #selector(NSApplication.terminate), keyEquivalent: "q"))
        menu.items.forEach { if $0.action != #selector(NSApplication.terminate) { $0.target = self } }
        statusItem.menu = menu
        showCodeOnFirstLaunch()
    }

    /// Dimmed until the phone is connected.
    func refreshIcon() { statusItem.button?.appearsDisabled = !link.isOpen }

    func menuWillOpen(_: NSMenu) {
        statusLine.title = if code == nil { "No link code. Quit and reopen" }
            else if !PhoneLink.bluetoothIsOn { "Bluetooth is off" }
            else if link.isOpen { mismatch ?? "Phone connected" }
            else { "Phone not connected" }
        updateItem.title = updater.installing.map { "Updating to \($0)…" } ?? "Check for Updates…"
        loginItem.state = SMAppService.mainApp.status == .enabled ? .on : .off
    }

    /// Which app is too old, if the two no longer work together.
    private var mismatch: String? {
        guard let mine = Updater.current, let phone = flow.phoneVersion, !mine.worksWith(phone) else { return nil }
        return phone < mine ? "Phone app needs an update" : "This app needs an update"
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
        alert.informativeText = "In Unlatch on your phone, choose Link your Mac, then scan this or type the code below it. Anyone with this code could pretend to be your Mac, so keep it to yourself."
        alert.accessoryView = LinkCodeView(code: code)
        alert.runModal()
    }

    @objc private func checkForUpdates() {
        Task {
            progress.show("Checking for updates…")
            updater.onInstalling = { [progress] in progress.show("Updating to \($0). Unlatch will reopen by itself.") }
            let outcome = await updater.check()
            updater.onInstalling = { _ in }
            progress.close()
            let alert = NSAlert()
            switch outcome {
            case .installing, .waiting: return // The new version is about to open, or will be after an unlock.
            case .upToDate: alert.messageText = "Unlatch is up to date"
            case .busy: alert.messageText = "Unlatch is already looking for an update"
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
