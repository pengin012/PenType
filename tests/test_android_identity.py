# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
"""Android の識別子と権限を、APK を作る前にも確認する。"""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ANDROID = Path(__file__).resolve().parents[1] / 'upstream/meltype/android/app'
NS = '{http://schemas.android.com/apk/res/android}'


class AndroidIdentityTests(unittest.TestCase):
    def test_package_and_components_are_isolated(self):
        gradle = (ANDROID / 'build.gradle.kts').read_text()
        self.assertIn('applicationId = "io.github.pengin012.pentype"', gradle)
        manifest = ET.parse(ANDROID / 'src/main/AndroidManifest.xml').getroot()
        app = manifest.find('application')
        self.assertEqual('app.meltype.keyboard.MainActivity', app.find('activity').get(NS + 'name'))
        service = app.find('service')
        self.assertEqual('app.meltype.keyboard.KeyboardService', service.get(NS + 'name'))
        self.assertEqual('android.permission.BIND_INPUT_METHOD', service.get(NS + 'permission'))
        self.assertEqual('PenType', ET.parse(ANDROID / 'src/main/res/values/strings.xml').find("string[@name='app_name']").text)

    def test_input_data_has_only_loopback_network_permission(self):
        manifest = ET.parse(ANDROID / 'src/main/AndroidManifest.xml').getroot()
        permissions = {item.get(NS + 'name') for item in manifest.findall('uses-permission')}
        # Zenzai の llama-server と端末内 (127.0.0.1) だけで話すための INTERNET だけを認める。ほかのネットワーク権限は付けない。
        self.assertEqual({'android.permission.VIBRATE', 'android.permission.INTERNET'}, permissions)
        self.assertEqual('false', manifest.find('application').get(NS + 'allowBackup'))
        # llama-server は APK の lib/ から nativeLibraryDir へ展開して実行する。展開されないとサーバーが置かれない。
        self.assertEqual('true', manifest.find('application').get(NS + 'extractNativeLibs'))


if __name__ == '__main__':
    unittest.main()
