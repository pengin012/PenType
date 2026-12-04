# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
"""Cross-check macOS identifiers without installing an input method."""
import os
from pathlib import Path
import plistlib
import subprocess
import tempfile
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

    def test_legacy_entry_points_stop_before_modifying_home(self):
        with tempfile.TemporaryDirectory() as home:
            marker = Path(home) / 'Applications' / 'Meltype Settings.app' / 'marker'
            marker.parent.mkdir(parents=True)
            marker.write_text('existing Meltype')
            env = {**os.environ, 'HOME': home}
            for script, args in [
                ('install.sh', []),
                ('install-app.sh', ['source.app', str(marker.parent)]),
                ('install-app.sh', ['--prepared', 'stage', str(marker.parent), 'manual', 'receipt']),
                ('install-settings-app.sh', ['source.app']),
                ('start-input-method.sh', [str(marker.parent)]),
                ('update.sh', []),
                ('package.sh', []),
                ('build-cli.sh', []),
                ('build-cli.sh', ['--setup', '--install']),
                ('build-cli.sh', ['--all']),
            ]:
                with self.subTest(script=script, args=args):
                    result = subprocess.run(['bash', str(MAC / script), *args], env=env, capture_output=True, text=True)
                    self.assertNotEqual(0, result.returncode)
                    self.assertIn('準備中', result.stderr)
                    self.assertEqual('existing Meltype', marker.read_text())

    def test_test_installer_wont_replace_existing_pentype(self):
        with tempfile.TemporaryDirectory() as home:
            app = Path(home) / 'Library' / 'Input Methods' / 'PenType.app'
            app.mkdir(parents=True)
            marker = app / 'marker'
            marker.write_text('existing PenType')
            result = subprocess.run(['bash', str(MAC / 'install-pentype-test.sh')],
                                    env={**os.environ, 'HOME': home}, capture_output=True, text=True)
            self.assertNotEqual(0, result.returncode)
            self.assertIn('上書きせず', result.stderr)
            self.assertEqual('existing PenType', marker.read_text())


if __name__ == '__main__':
    unittest.main()
