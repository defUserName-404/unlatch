// Draws the app icon and writes an .iconset folder. Usage: swift make-icon.swift <folder>
// Shapes match android/app/src/main/res/drawable/ic_launcher_foreground.xml.
import AppKit

let folder = URL(fileURLWithPath: CommandLine.arguments[1])
try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)

func color(_ hex: Int) -> CGColor {
    CGColor(srgbRed: CGFloat(hex >> 16 & 255) / 255, green: CGFloat(hex >> 8 & 255) / 255, blue: CGFloat(hex & 255) / 255, alpha: 1)
}

func draw(pixels: Int) -> Data {
    let c = CGContext(data: nil, width: pixels, height: pixels, bitsPerComponent: 8, bytesPerRow: 0,
                      space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    let s = CGFloat(pixels) / 1024
    c.scaleBy(x: s, y: s)
    let tile = CGRect(x: 100, y: 100, width: 824, height: 824) // Apple's icon grid
    c.addPath(CGPath(roundedRect: tile, cornerWidth: 185, cornerHeight: 185, transform: nil))
    c.setFillColor(color(0x0B3D3A))
    c.fillPath()

    // The mark's 108-unit grid, centered on the tile, with y pointing down.
    c.translateBy(x: 512, y: 512)
    c.scaleBy(x: 10.4, y: -10.4)
    c.translateBy(x: -54, y: -48)
    c.setStrokeColor(color(0xFFD166))
    c.setLineWidth(3.8)
    c.setLineCap(.round)
    for (r, left, right) in [(25.0, 57.0, 60.0), (17.5, 67.0, 69.0), (10.0, 62.0, 62.0)] {
        c.move(to: CGPoint(x: 54 - r, y: left))
        c.addLine(to: CGPoint(x: 54 - r, y: 49))
        c.addArc(center: CGPoint(x: 54, y: 49), radius: r, startAngle: .pi, endAngle: 2 * .pi, clockwise: false)
        c.addLine(to: CGPoint(x: 54 + r, y: right))
    }
    c.strokePath()
    c.setFillColor(color(0xFFFFFF))
    c.fillEllipse(in: CGRect(x: 49.2, y: 46.5, width: 9.6, height: 9.6))
    c.addLines(between: [CGPoint(x: 51.7, y: 54), CGPoint(x: 56.3, y: 54), CGPoint(x: 58.2, y: 72), CGPoint(x: 49.8, y: 72)])
    c.closePath()
    c.fillPath()
    return NSBitmapImageRep(cgImage: c.makeImage()!).representation(using: .png, properties: [:])!
}

for size in [16, 32, 128, 256, 512] {
    try draw(pixels: size).write(to: folder.appendingPathComponent("icon_\(size)x\(size).png"))
    try draw(pixels: size * 2).write(to: folder.appendingPathComponent("icon_\(size)x\(size)@2x.png"))
}
