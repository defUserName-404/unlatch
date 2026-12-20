import AppKit
import ServiceManagement

/// The menu bar icon, its menu, and the messages opened from it.
@MainActor
final class StatusMenu: NSObject, NSMenuDelegate {
    private let link: PhoneLink
    private let updater: Updater
    private let code: String?

    private let statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
    private let statusLine = NSMenuItem(title: "", action: nil, keyEquivalent: "")
    private let loginItem = NSMenuItem(title: "Open at Login", action: #selector(toggleLogin), keyEquivalent: "")

    init(link: PhoneLink, updater: Updater, code: String?) {
        self.link = link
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
        menu.addItem(NSMenuItem(title: "Check for Updates…", action: #selector(checkForUpdates), keyEquivalent: ""))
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
            case .installing, .waiting: return // The new version is about to open, or will be after an unlock.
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
