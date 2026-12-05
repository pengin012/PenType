// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

import AppKit

let inputSource = "io.github.pengin012.inputmethod.PenType.Japanese"
let app = NSApplication.shared
app.setActivationPolicy(.regular)
let window = NSWindow(contentRect: NSRect(x: 80, y: 80, width: 480, height: 240),
                      styleMask: [.titled, .closable], backing: .buffered, defer: false)
let editor = NSTextView(frame: NSRect(x: 0, y: 0, width: 480, height: 240))
editor.isRichText = false
window.contentView = editor
window.makeKeyAndOrderFront(nil)
window.makeFirstResponder(editor)
app.activate()

// Post synthetic key events only to this test editor, using the AppKit text input system.
let keys: [(UInt16, String)] = [(45, "n"), (34, "i"), (4, "h"), (31, "o"),
                               (45, "n"), (5, "g"), (31, "o"), (49, " "), (36, "\r")]
DispatchQueue.main.asyncAfter(deadline: .now() + 1) {
    guard let context = editor.inputContext,
          context.keyboardInputSources?.contains(inputSource) == true else {
        print("PenType does not appear in the AppKit editor input-source list.")
        exit(7)
    }
    context.selectedKeyboardInputSource = inputSource
    DispatchQueue.main.asyncAfter(deadline: .now() + 1) {
        guard context.selectedKeyboardInputSource == inputSource else {
            print("The AppKit editor could not select PenType.")
            exit(8)
        }
        for (i, (keyCode, character)) in keys.enumerated() {
            DispatchQueue.main.asyncAfter(deadline: .now() + Double(i) * 0.15) {
                guard let event = NSEvent.keyEvent(with: .keyDown, location: .zero, modifierFlags: [],
                    timestamp: ProcessInfo.processInfo.systemUptime, windowNumber: window.windowNumber,
                    context: nil, characters: character, charactersIgnoringModifiers: character,
                    isARepeat: false, keyCode: keyCode) else { exit(9) }
                editor.keyDown(with: event)
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
            let committed = editor.string.trimmingCharacters(in: .whitespacesAndNewlines)
            guard committed == "日本語", !editor.hasMarkedText() else {
                print("Expected committed Japanese text but received: \(String(reflecting: committed))")
                exit(10)
            }
            print("PenType was available and committed 日本語 in a fresh AppKit editor.")
            exit(0)
        }
    }
}
app.run()
