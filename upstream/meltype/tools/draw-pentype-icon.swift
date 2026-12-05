// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
// PenType のデスクトップ用アイコンと、macOS 入力メニューの単色テンプレートを生成する。
import AppKit

func raster(size: Int, menu: Bool) throws -> NSBitmapImageRep {
    guard let bitmap = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: size, pixelsHigh: size,
        bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
        bytesPerRow: 0, bitsPerPixel: 0),
        let context = NSGraphicsContext(bitmapImageRep: bitmap) else { throw CocoaError(.fileWriteUnknown) }
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = context
    context.cgContext.clear(CGRect(x: 0, y: 0, width: size, height: size))
    let scale = CGFloat(size) / 100
    let transform = NSAffineTransform()
    transform.scale(by: scale)
    transform.concat()
    if !menu {
        NSColor(calibratedRed: 0.06, green: 0.12, blue: 0.22, alpha: 1).setFill()
        NSBezierPath(roundedRect: NSRect(x: 3, y: 3, width: 94, height: 94), xRadius: 24, yRadius: 24).fill()
    }
    let ink = menu ? NSColor.black : NSColor.white
    ink.setStroke()
    let p = NSBezierPath()
    p.lineWidth = 10
    p.lineCapStyle = .round
    p.lineJoinStyle = .round
    p.move(to: NSPoint(x: 31, y: 20))
    p.line(to: NSPoint(x: 31, y: 79))
    p.line(to: NSPoint(x: 52, y: 79))
    p.curve(to: NSPoint(x: 52, y: 46), controlPoint1: NSPoint(x: 78, y: 79), controlPoint2: NSPoint(x: 78, y: 46))
    p.line(to: NSPoint(x: 31, y: 46))
    p.stroke()
    (menu ? ink : NSColor(srgbRed: 0.26, green: 0.85, blue: 0.78, alpha: 1)).setStroke()
    let pen = NSBezierPath()
    pen.lineWidth = 8
    pen.lineCapStyle = .round
    pen.move(to: NSPoint(x: 53, y: 22))
    pen.line(to: NSPoint(x: 73, y: 35))
    pen.stroke()
    NSGraphicsContext.restoreGraphicsState()
    if menu { bitmap.size = NSSize(width: 18, height: 18) }
    return bitmap
}

func png(size: Int) throws -> Data {
    guard let data = try raster(size: size, menu: false).representation(using: .png, properties: [:])
    else { throw CocoaError(.fileWriteUnknown) }
    return data
}

func write(_ data: Data, to path: String) throws {
    try data.write(to: URL(fileURLWithPath: path), options: .atomic)
}

let menuImage = NSImage(size: NSSize(width: 18, height: 18))
for size in [18, 36] { menuImage.addRepresentation(try raster(size: size, menu: true)) }
guard let template = menuImage.tiffRepresentation else { throw CocoaError(.fileWriteUnknown) }
try write(template, to: "mac/Resources/PenTypeInputMark.tiff")
try write(png(size: 512), to: "mac/Resources/Settings/icon.png")
try write(png(size: 128), to: "linux/icon.png")

// ICO は各スケールの PNG を内包する。256px は 0 で表す。
let sizes = [16, 20, 24, 32, 40, 48, 64, 128, 256]
let images = try sizes.map { try png(size: $0) }
var ico = Data()
func append(_ value: UInt32, bytes: Int) {
    for i in 0..<bytes { ico.append(UInt8(truncatingIfNeeded: value >> (8 * i))) }
}
append(0, bytes: 2)
append(1, bytes: 2)
append(UInt32(sizes.count), bytes: 2)
var offset = 6 + 16 * sizes.count
for (size, image) in zip(sizes, images) {
    let dimension = UInt8(truncatingIfNeeded: size)
    ico.append(contentsOf: [dimension, dimension, 0, 0])
    append(1, bytes: 2)
    append(32, bytes: 2)
    append(UInt32(image.count), bytes: 4)
    append(UInt32(offset), bytes: 4)
    offset += image.count
}
for image in images { ico.append(image) }
try write(ico, to: "native/tip/meltype.ico")
