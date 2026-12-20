import AppKit

/// The Unlatch mark for the menu bar. Same shapes as the app icon, on its 108-unit grid.
enum Mark {
    static func menuBarImage() -> NSImage {
        let image = NSImage(size: NSSize(width: 18, height: 18), flipped: true) { rect in
            guard let context = NSGraphicsContext.current?.cgContext else { return false }
            let unit = rect.width / 62
            context.scaleBy(x: unit, y: unit)
            context.translateBy(x: -23, y: -18)
            context.setLineWidth(5)
            context.setLineCap(.round)
            for path in ridges { context.addPath(path) }
            context.strokePath()
            context.addPath(keyhole)
            context.fillPath()
            return true
        }
        image.isTemplate = true // Lets macOS pick the right color for the menu bar.
        return image
    }

    private static let ridges = [
        arch(radius: 25, left: 57, right: 60),
        arch(radius: 17.5, left: 67, right: 69),
        arch(radius: 10, left: 62, right: 62),
    ]

    private static func arch(radius: CGFloat, left: CGFloat, right: CGFloat) -> CGPath {
        let path = CGMutablePath()
        path.move(to: CGPoint(x: 54 - radius, y: left))
        path.addLine(to: CGPoint(x: 54 - radius, y: 49))
        path.addArc(center: CGPoint(x: 54, y: 49), radius: radius, startAngle: .pi, endAngle: 2 * .pi, clockwise: false)
        path.addLine(to: CGPoint(x: 54 + radius, y: right))
        return path
    }

    private static let keyhole: CGPath = {
        let path = CGMutablePath()
        path.addEllipse(in: CGRect(x: 49.2, y: 46.5, width: 9.6, height: 9.6))
        path.addLines(between: [
            CGPoint(x: 51.7, y: 54), CGPoint(x: 56.3, y: 54), CGPoint(x: 58.2, y: 72), CGPoint(x: 49.8, y: 72),
        ])
        path.closeSubpath()
        return path
    }()
}
