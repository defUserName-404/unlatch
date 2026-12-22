import AppKit

/// Shows the link code. A normal window, not an alert: an alert opened at launch holds back the main
/// queue until it is closed, and the phone checks the code while it is still on screen.
@MainActor
final class LinkCodeWindow {
    private static let width = 340.0
    private let code: String
    private lazy var window = makeWindow()

    init(code: String) { self.code = code }

    func show() {
        if !window.isVisible { window.center() }
        NSApp.activate()
        window.makeKeyAndOrderFront(nil)
    }

    private func makeWindow() -> NSWindow {
        let title = NSTextField(labelWithString: "Link your phone")
        title.font = .boldSystemFont(ofSize: 15)
        let text = NSTextField(wrappingLabelWithString: "In Unlatch on your phone, choose Link your Mac, then scan this or type the code below it. Your phone says when it is linked.")
        let warning = NSTextField(wrappingLabelWithString: "Anyone with this code could pretend to be your Mac, so keep it to yourself.")
        warning.textColor = .secondaryLabelColor
        for label in [text, warning] {
            label.alignment = .center
            label.isSelectable = false
            label.widthAnchor.constraint(equalToConstant: Self.width).isActive = true
        }
        let done = NSButton(title: "Done", target: nil, action: #selector(NSWindow.performClose))
        done.keyEquivalent = "\r"

        let page = NSStackView(views: [title, text, LinkCodeView(code: code), warning, done])
        page.orientation = .vertical
        page.spacing = 16
        page.edgeInsets = NSEdgeInsets(top: 20, left: 24, bottom: 20, right: 24)
        page.widthAnchor.constraint(equalToConstant: Self.width + 48).isActive = true
        let window = NSWindow(contentRect: .zero, styleMask: [.titled, .closable], backing: .buffered, defer: true)
        window.title = "Unlatch"
        window.isReleasedWhenClosed = false
        window.contentView = page
        window.setContentSize(page.fittingSize)
        return window
    }
}
