// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

import Carbon
import Foundation

func property<T>(_ source: TISInputSource, _ key: CFString) -> T? {
    guard let pointer = TISGetInputSourceProperty(source, key) else { return nil }
    return Unmanaged<AnyObject>.fromOpaque(pointer).takeUnretainedValue() as? T
}

let id = "io.github.pengin012.inputmethod.PenType.Japanese"
let bundleID = "io.github.pengin012.inputmethod.PenType"
let sources = TISCreateInputSourceList(nil, true)?.takeRetainedValue() as? [TISInputSource] ?? []
let matches = sources.filter { property($0, kTISPropertyBundleID) as String? == bundleID }
for source in matches {
    let sourceID: String = property(source, kTISPropertyInputSourceID) ?? "(unknown)"
    let enabled: Bool = property(source, kTISPropertyInputSourceIsEnabled) ?? false
    let selectable: Bool = property(source, kTISPropertyInputSourceIsSelectCapable) ?? false
    print("\(sourceID) enabled=\(enabled) selectable=\(selectable)")
}
let assertion = CommandLine.arguments.dropFirst().first ?? "list"
if assertion == "absent" { exit(matches.isEmpty ? 0 : 1) }
guard let japanese = matches.first(where: { property($0, kTISPropertyInputSourceID) as String? == id }),
      property(japanese, kTISPropertyInputSourceIsSelectCapable) as Bool? == true
else { exit(2) }
if assertion == "listed" { exit(0) }
if assertion == "current" {
    guard let current = TISCopyCurrentKeyboardInputSource()?.takeRetainedValue()
    else { exit(5) }
    let currentID: String = property(current, kTISPropertyInputSourceID) ?? "(unknown)"
    print("Current input source: \(currentID)")
    exit(currentID == id ? 0 : 5)
}
guard assertion == "select" else { exit(3) }
// Respect macOS's registration consent. Only select when the source is already enabled.
guard property(japanese, kTISPropertyInputSourceIsEnabled) as Bool? == true else { exit(4) }
let selectionStatus = TISSelectInputSource(japanese)
print("TISSelectInputSource OSStatus: \(selectionStatus)")
exit(selectionStatus == noErr ? 0 : 6)
