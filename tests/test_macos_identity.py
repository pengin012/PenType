# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
"""Cross-check macOS identifiers without installing an input method."""
from pathlib import Path
import plistlib
import subprocess
import unittest

MAC = Path(__file__).resolve().parents[1] / 'upstream' / 'meltype' / 'mac'
INPUT_ID = 'io.github.pengin012.PenType.InputMethod'
SETTINGS_ID = 'io.github.pengin012.PenType.Settings'


class MacIdentityTests(unittest.TestCase):
    def test_input_source_identifiers_match(self):
        with (MAC / 'Resources/Info.plist').open('rb') as file:
            info = plistlib.load(file)
        self.assertEqual(INPUT_ID, info['CFBundleIdentifier'])
        self.assertEqual(INPUT_ID, info['TISInputSourceID'])
        self.assertEqual(INPUT_ID + '_Connection', info['InputMethodConnectionName'])
        modes = info['ComponentInputModeDict']['tsInputModeListKey']
        self.assertEqual(INPUT_ID + '.Japanese', modes[INPUT_ID + '.Japanese']['TISInputSourceID'])
        self.assertIn('"' + INPUT_ID + '"', (MAC / 'Sources/MeltypeIME/InputSourceRegistration.swift').read_text())
        ports = {service['NSPortName'] for service in info['NSServices']}
        self.assertEqual({'PenTypeModeServices'}, ports)
        self.assertIn('"PenTypeModeServices"', (MAC / 'Sources/MeltypeIME/ModeServices.swift').read_text())

    def test_settings_bundle_and_lookup_match(self):
        with (MAC / 'Resources/Settings/Info.plist').open('rb') as file:
            info = plistlib.load(file)
        self.assertEqual(SETTINGS_ID, info['CFBundleIdentifier'])
        self.assertIn('"' + SETTINGS_ID + '"', (MAC / 'Sources/MeltypeIME/InputController.swift').read_text())

    def test_old_installer_refuses_to_run(self):
        result = subprocess.run(['bash', str(MAC / 'install.sh')], capture_output=True, text=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn('準備中', result.stderr)

    def test_build_rejects_install_flag(self):
        result = subprocess.run(['bash', str(MAC / 'build.sh'), '--install'], capture_output=True, text=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn('インストールは未対応', result.stderr)


if __name__ == '__main__':
    unittest.main()
