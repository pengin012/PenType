# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
"""Cross-check macOS identifiers without installing an input method."""
import os
from pathlib import Path
import plistlib
import shutil
import subprocess
import sys
import tempfile
import unittest

MAC = Path(__file__).resolve().parents[1] / 'upstream' / 'meltype' / 'mac'
INPUT_ID = 'io.github.pengin012.inputmethod.PenType'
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

    def test_pen_type_icons_cover_bundle_and_input_mode(self):
        with (MAC / 'Resources/Info.plist').open('rb') as file:
            info = plistlib.load(file)
        mode = info['ComponentInputModeDict']['tsInputModeListKey'][INPUT_ID + '.Japanese']
        menu_icon = 'PenTypeInputMark.tiff'
        self.assertEqual(menu_icon, info['tsInputMethodIconFileKey'])
        self.assertEqual(menu_icon, mode['tsInputModeMenuIconFileKey'])
        self.assertEqual(menu_icon, mode['tsInputModeAlternateMenuIconFileKey'])
        self.assertTrue(info['TISIconIsTemplate'] and mode['TISIconIsTemplate'])
        self.assertTrue((MAC / 'Resources' / menu_icon).is_file())
        self.assertEqual('PenType.icns', info['CFBundleIconFile'])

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
        self.assertIn('package-pentype-test.sh', result.stderr)
        self.assertEqual('', result.stdout)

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


@unittest.skipUnless(sys.platform == 'darwin', 'macOS bundle placement uses Darwin renamex_np')
class MacInstallerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        subprocess.run(['swift', 'build', '--package-path', str(MAC), '--product', 'InstallSupport'],
                       check=True, capture_output=True, text=True)
        output = subprocess.check_output(['swift', 'build', '--package-path', str(MAC), '--show-bin-path'], text=True)
        cls.support = Path(output.strip()) / 'InstallSupport'

    def setUp(self):
        work = self.enterContext(tempfile.TemporaryDirectory())
        root = Path(work)
        self.home = root / 'home'
        self.payload = root / 'build'
        self.script = root / 'install-pentype-test.sh'
        shutil.copy2(MAC / self.script.name, self.script)
        self.ime = self.home / 'Library' / 'Input Methods' / 'PenType.app'
        self.settings = self.home / 'Applications' / 'PenType Settings.app'
        self.data = self.home / 'Library' / 'Application Support' / 'PenType' / 'userdict.txt'
        self.data.parent.mkdir(parents=True)
        self.data.write_text('keep dictionary')
        stub = root / 'stub-launch-services.sh'
        # A registration call in these tests must never reach the logged-in session.
        stub.write_text('function /System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister { return 0; }\n')
        self.env = {**os.environ, 'HOME': str(self.home), 'BASH_ENV': str(stub)}

    def make_payload(self, version):
        if self.payload.exists():
            shutil.rmtree(self.payload)
        self.make_bundle(self.payload / self.ime.name, INPUT_ID, version, input_method=True)
        self.make_bundle(self.payload / self.settings.name, SETTINGS_ID, version)

    def make_bundle(self, app, identifier, version, *, input_method=False):
        contents = app / 'Contents'
        binaries = contents / 'MacOS'
        binaries.mkdir(parents=True)
        executable = binaries / 'Stub'
        executable.write_text('#!/bin/bash\nexit 0\n')
        executable.chmod(0o755)
        with (contents / 'Info.plist').open('wb') as file:
            plistlib.dump({'CFBundleIdentifier': identifier, 'CFBundleExecutable': executable.name,
                           'CFBundlePackageType': 'APPL', 'CFBundleVersion': version}, file)
        if input_method:
            shutil.copy2(self.support, binaries / 'MeltypeInstallSupport')
            registrar = binaries / 'MeltypeRegisterInputSource'
            registrar.write_text('#!/bin/bash\n[[ "$2" == --keep-input-menu ]] || exit 99\nexit "${PENTYPE_TEST_REGISTRATION_STATUS:-2}"\n')
            registrar.chmod(0o755)
        signed = subprocess.run(['codesign', '--force', '--deep', '--sign', '-', str(app)], capture_output=True, text=True)
        self.assertEqual(0, signed.returncode, signed.stderr)

    def install(self, *args, registration_status='2'):
        env = {**self.env, 'PENTYPE_TEST_REGISTRATION_STATUS': registration_status}
        return subprocess.run(['/bin/bash', str(self.script), *args], env=env, capture_output=True, text=True)

    def versions(self):
        return [plistlib.loads((app / 'Contents' / 'Info.plist').read_bytes())['CFBundleVersion']
                for app in (self.ime, self.settings)]

    def test_upgrade_keeps_bundle_paths_and_data(self):
        self.make_payload('1')
        result = self.install()
        self.assertEqual(0, result.returncode, result.stderr)
        original = [app.stat().st_ino for app in (self.ime, self.settings)]

        self.make_payload('2')
        result = self.install('--upgrade')
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual(['2', '2'], self.versions())
        self.assertEqual(original, [app.stat().st_ino for app in (self.ime, self.settings)])
        self.assertEqual('keep dictionary', self.data.read_text())

    def test_upgrade_rolls_back_both_apps_if_registration_fails(self):
        self.make_payload('1')
        result = self.install()
        self.assertEqual(0, result.returncode, result.stderr)
        self.make_payload('2')

        result = self.install('--upgrade', registration_status='51')
        self.assertEqual(51, result.returncode, result.stderr)
        self.assertEqual(['1', '1'], self.versions())
        self.assertEqual([], list(self.ime.parent.glob('.PenType.stage.*')))
        self.assertEqual([], list(self.settings.parent.glob('.PenType.stage.*')))

    def test_upgrade_rejects_a_different_app_at_the_destination(self):
        self.make_bundle(self.ime, 'example.other.app', '10')
        result = self.install('--upgrade')
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertIn('更新先の PenType を確認できません', result.stderr)
        self.assertFalse(self.settings.exists())


if __name__ == '__main__':
    unittest.main()
