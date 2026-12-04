// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
// PenType の設定アイコンと、macOS のメニューバー用テンプレートを生成する。
import AppKit

func icon(size: Int, menu: Bool, path: String) throws {
    let image = NSImage(size: NSSize(width: size, height: size))
    image.lockFocus()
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
    if !menu {
        NSColor(calibratedRed: 0.26, green: 0.85, blue: 0.78, alpha: 1).setStroke()
        let pen = NSBezierPath()
        pen.lineWidth = 6
        pen.lineCapStyle = .round
        pen.move(to: NSPoint(x: 53, y: 22))
        pen.line(to: NSPoint(x: 73, y: 35))
        pen.stroke()
    }
    image.unlockFocus()
    guard let tiff = image.tiffRepresentation, let bitmap = NSBitmapImageRep(data: tiff) else { throw CocoaError(.fileWriteUnknown) }
    let data = menu ? bitmap.representation(using: .tiff, properties: [:]) : bitmap.representation(using: .png, properties: [:])
    guard let data else { throw CocoaError(.fileWriteUnknown) }
    try data.write(to: URL(fileURLWithPath: path), options: .atomic)
    // Retina 環境でも出力ピクセル数を固定する。
    let resize = Process()
    resize.executableURL = URL(fileURLWithPath: "/usr/bin/sips")
    resize.arguments = ["-Z", String(size), path]
    resize.standardOutput = FileHandle.nullDevice
    try resize.run()
    resize.waitUntilExit()
    guard resize.terminationStatus == 0 else { throw CocoaError(.fileWriteUnknown) }
}
try icon(size: 36, menu: true, path: "mac/Resources/icon.tiff")
try icon(size: 512, menu: false, path: "mac/Resources/Settings/icon.png")
