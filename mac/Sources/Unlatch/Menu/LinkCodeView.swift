import AppKit
import CoreImage.CIFilterBuiltins
import UnlatchCore

/// The link code as a QR picture, with the same code as text below it.
final class LinkCodeView: NSStackView {
    private static let side = 200.0

    init(code: String) {
        super.init(frame: .zero)
        orientation = .vertical
        spacing = 14
        if let image = Self.qrImage(LinkCode.qrText(code)) {
            let view = NSImageView(image: image)
            view.setAccessibilityLabel("QR code for linking your phone")
            addArrangedSubview(view)
        }
        let label = NSTextField(labelWithString: LinkCode.grouped(code))
        label.font = .monospacedSystemFont(ofSize: 17, weight: .semibold)
        label.isSelectable = true
        addArrangedSubview(label)
        setFrameSize(fittingSize)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("not used") }

    private static func qrImage(_ text: String) -> NSImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(text.utf8)
        filter.correctionLevel = "M"
        guard let code = filter.outputImage else { return nil }
        // Scaled up in whole steps to stay sharp, on white with a margin so it scans in dark mode.
        let step = (side * 2 / (code.extent.width + 8)).rounded(.down)
        let big = code.transformed(by: CGAffineTransform(scaleX: step, y: step))
        let page = big.extent.insetBy(dx: -4 * step, dy: -4 * step)
        let onWhite = big.composited(over: CIImage(color: .white).cropped(to: page))
        guard let picture = CIContext().createCGImage(onWhite, from: page) else { return nil }
        return NSImage(cgImage: picture, size: NSSize(width: side, height: side))
    }
}
