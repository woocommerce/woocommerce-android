// Draws the caption of a promo screenshot, centered on a transparent image.
// Usage: draw_caption.swift <metadata/android/{locale}/caption.txt> <font name> <font size> <width> <height> <output.png>

import AppKit

let args = CommandLine.arguments
let captionFile = URL(fileURLWithPath: args[1])
let size = NSSize(width: Double(args[4])!, height: Double(args[5])!)

let paragraphStyle = NSMutableParagraphStyle()
paragraphStyle.alignment = .center
let text = try String(contentsOf: captionFile, encoding: .utf8).trimmingCharacters(in: .whitespacesAndNewlines)

func caption(fontSize: Double) -> NSAttributedString {
    NSAttributedString(string: text, attributes: [
        .font: NSFont(name: args[2], size: fontSize)!,
        .foregroundColor: NSColor.white,
        .paragraphStyle: paragraphStyle,
        // Selects the Chinese, Japanese or Korean variant of the characters missing from the font
        NSAttributedString.Key(kCTLanguageAttributeName as String): captionFile.deletingLastPathComponent().lastPathComponent
    ])
}

func wrappedHeight(_ caption: NSAttributedString) -> Double {
    caption.boundingRect(with: NSSize(width: size.width, height: 0), options: .usesLineFragmentOrigin).height
}

// Shrinks long captions to keep the line breaks of the translation, or wraps them if they would get too small
let maxFontSize = Double(args[3])!
let candidates = stride(from: maxFontSize, through: maxFontSize * 0.75, by: -2).map(caption(fontSize:))
let fittingCaption = candidates.first { $0.size().width <= size.width && $0.size().height <= size.height }
    ?? candidates.first { wrappedHeight($0) <= size.height }
    ?? candidates.last!

let image = NSBitmapImageRep(
    bitmapDataPlanes: nil, pixelsWide: Int(size.width), pixelsHigh: Int(size.height), bitsPerSample: 8,
    samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0
)!
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: image)
let height = wrappedHeight(fittingCaption)
fittingCaption.draw(
    with: NSRect(x: 0, y: (size.height - height) / 2, width: size.width, height: height),
    options: .usesLineFragmentOrigin
)
try image.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[6]))
