import AppKit

/// A small window with one line of text, for work that the user started and has to wait for.
@MainActor
final class ProgressWindow {
    private let label = NSTextField(labelWithString: "")
    private lazy var window: NSWindow = {
        let spinner = NSProgressIndicator()
        spinner.style = .spinning
        spinner.controlSize = .small
        spinner.startAnimation(nil)
        let row = NSStackView(views: [spinner, label])
        row.spacing = 12
        row.edgeInsets = NSEdgeInsets(top: 20, left: 24, bottom: 20, right: 24)
        let window = NSWindow(contentRect: .zero, styleMask: [.titled], backing: .buffered, defer: true)
        window.title = "Unlatch"
        window.isReleasedWhenClosed = false
        window.contentView = row
        return window
    }()

    func show(_ text: String) {
        label.stringValue = text
        window.setContentSize(window.contentView?.fittingSize ?? .zero)
        guard !window.isVisible else { return }
        window.center()
        NSApp.activate()
        window.makeKeyAndOrderFront(nil)
    }

    func close() { window.orderOut(nil) }
}
