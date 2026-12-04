// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

import AppKit

@MainActor
private final class Installer: NSObject, NSApplicationDelegate, NSWindowDelegate {
    private let window = NSWindow(
        // 待っている画面では、許可と手動での追加の案内を折り返して表示する。
        contentRect: NSRect(x: 0, y: 0, width: 480, height: 240),
        styleMask: [.titled, .closable], backing: .buffered, defer: false
    )
    private let status = NSTextField(wrappingLabelWithString: """
        この Mac のアカウントに入力ソースと設定アプリを追加します。
        途中で macOS が PenType の有効化を確認したら、「許可」を押してください。
        """)
    private let progress = NSProgressIndicator()
    private let keyboard = NSButton(title: "キーボード設定…", target: nil, action: nil)
    private let primary = NSButton(title: "インストール", target: nil, action: nil)
    private let close = NSButton(title: "閉じる", target: nil, action: nil)
    private var isWorking = false
    private var isUpgrade: Bool {
        let files = FileManager.default
        let home = files.homeDirectoryForCurrentUser
        return ["Library/Input Methods/PenType.app", "Applications/PenType Settings.app"].contains { path in
            let target = home.appendingPathComponent(path).path
            return files.fileExists(atPath: target) || (try? files.destinationOfSymbolicLink(atPath: target)) != nil
        }
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        window.title = "PenType インストーラー"
        window.delegate = self
        window.isReleasedWhenClosed = false

        let heading = NSTextField(labelWithString: isUpgrade ? "PenType を更新" : "PenType をインストール")
        if isUpgrade {
            primary.title = "更新…"
            status.stringValue = "既存の PenType と設定アプリを更新します。設定とユーザー辞書は引き継がれます。更新後はログアウトして再ログインしてください。"
        }
        heading.font = .systemFont(ofSize: 22, weight: .semibold)
        status.font = .systemFont(ofSize: 14)
        progress.style = .spinning
        progress.controlSize = .small
        progress.isDisplayedWhenStopped = false
        progress.setAccessibilityLabel("インストール処理の進行状況")
        keyboard.target = self
        keyboard.action = #selector(openKeyboardSettings)
        keyboard.isHidden = true
        primary.target = self
        primary.action = #selector(install)
        primary.keyEquivalent = "\r"
        close.target = self
        close.action = #selector(finish)

        let footer = NSStackView(views: [progress, keyboard, close, primary])
        footer.alignment = .centerY
        footer.spacing = 10
        let content = NSView()
        for view in [heading, status, footer] {
            view.translatesAutoresizingMaskIntoConstraints = false
            content.addSubview(view)
        }
        window.contentView = content
        NSLayoutConstraint.activate([
            heading.leadingAnchor.constraint(equalTo: content.leadingAnchor, constant: 24),
            heading.topAnchor.constraint(equalTo: content.topAnchor, constant: 24),
            status.leadingAnchor.constraint(equalTo: heading.leadingAnchor),
            status.trailingAnchor.constraint(equalTo: content.trailingAnchor, constant: -24),
            status.topAnchor.constraint(equalTo: heading.bottomAnchor, constant: 12),
            // 案内が長いときはボタンに重ねず、ウィンドウを縦に伸ばす。
            status.bottomAnchor.constraint(lessThanOrEqualTo: footer.topAnchor, constant: -16),
            footer.trailingAnchor.constraint(equalTo: status.trailingAnchor),
            footer.bottomAnchor.constraint(equalTo: content.bottomAnchor, constant: -20),
        ])
        window.center()
        window.makeKeyAndOrderFront(nil)
        activate()
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }
    func windowShouldClose(_ sender: NSWindow) -> Bool { !isWorking }
    func applicationShouldTerminate(_ sender: NSApplication) -> NSApplication.TerminateReply {
        isWorking ? .terminateCancel : .terminateNow
    }

    @objc private func finish() {
        window.performClose(nil)
    }

    @objc private func openKeyboardSettings() {
        let settings = URL(string: "x-apple.systempreferences:com.apple.Keyboard-Settings.extension")!
        NSWorkspace.shared.open(settings)
    }

    @objc private func install() {
        if isUpgrade {
            let confirmation = NSAlert()
            confirmation.messageText = "この Mac の PenType を更新しますか？"
            confirmation.informativeText = "入力ソースと設定アプリをこのディスクイメージの版に入れ替えます。"
            confirmation.addButton(withTitle: "更新する")
            confirmation.addButton(withTitle: "キャンセル")
            confirmation.beginSheetModal(for: window) { response in
                if response == .alertFirstButtonReturn { self.startPlacement(upgrade: true) }
            }
        } else {
            startPlacement(upgrade: false)
        }
    }

    private func startPlacement(upgrade: Bool) {
        // アプリのバンドルには必ず Resources があり、無ければ壊れた DMG なので止める。
        let script = Bundle.main.resourceURL!.appendingPathComponent("install-pentype-test.sh")
        let args = upgrade ? [script.path, "--upgrade"] : [script.path]
        status.stringValue = upgrade ? "PenType を更新しています…" : "PenType を配置して入力ソースに登録しています…"
        isWorking = true
        primary.isEnabled = false
        close.isEnabled = false
        progress.startAnimation(nil)
        launch(URL(fileURLWithPath: "/bin/bash"), args) { exitCode, details in
            self.isWorking = false
            self.progress.stopAnimation(nil)
            self.primary.isEnabled = true
            self.close.isEnabled = true
            guard exitCode == 0 else {
                self.status.stringValue = upgrade ? "更新を完了できませんでした。" : "インストールを完了できませんでした。"
                self.showDetails(details)
                return
            }
            self.primary.isHidden = true
            self.close.keyEquivalent = "\r"
            self.keyboard.isHidden = false
            self.status.stringValue = upgrade
                ? "PenType を更新しました。入力メニューに新版を反映するには、ログアウトして再ログインしてください。"
                : "システム設定 → キーボード → 入力ソース → 編集… → ＋ → 日本語から PenType を追加してください。表示されない場合はログアウトして再ログインしてください。"
        }
    }

    private func activate() {
        if #available(macOS 14, *) {
            NSApp.activate()
        } else {
            NSApp.activate(ignoringOtherApps: true)
        }
    }

    private func launch(_ executable: URL, _ arguments: [String], completion: @escaping (Int32?, String) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let process = Process()
            let output = Pipe()
            process.executableURL = executable
            process.arguments = arguments
            process.standardOutput = output
            process.standardError = output
            let result: (Int32?, String)
            do {
                try process.run()
                let data = output.fileHandleForReading.readDataToEndOfFile()
                process.waitUntilExit()
                result = (process.terminationStatus, String(decoding: data, as: UTF8.self))
            } catch {
                result = (nil, error.localizedDescription)
            }
            DispatchQueue.main.async { completion(result.0, result.1) }
        }
    }

    private func showDetails(_ details: String) {
        let alert = NSAlert()
        alert.messageText = "PenType のインストール"
        alert.informativeText = details.split(whereSeparator: \.isNewline).suffix(5).joined(separator: "\n")
        alert.addButton(withTitle: "OK")
        alert.beginSheetModal(for: window)
    }
}

@main
private enum InstallerApp {
    @MainActor
    static func main() {
        let app = NSApplication.shared
        let installer = Installer()
        app.setActivationPolicy(.regular)
        app.delegate = installer
        withExtendedLifetime(installer) { app.run() }
    }
}
