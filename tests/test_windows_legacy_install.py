# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors

import pathlib
import unittest


class WindowsLegacyInstallTests(unittest.TestCase):
    def test_powershell_entry_points_stop_before_host_changes(self):
        source = pathlib.Path(__file__).resolve().parents[1] / "upstream/meltype"
        for name in (
            "Install-Meltype.ps1", "Build-Package.ps1", "packaging/install.ps1",
            "packaging/update.ps1", "packaging/setup-ime.ps1", "native/tip/Register-Tip.ps1",
        ):
            with self.subTest(name=name):
                script = (source / name).read_text(encoding="utf-8-sig")
                preamble = script.split("\nthrow 'PenType:", maxsplit=1)[0]
                lines = [line for line in preamble.splitlines() if line.strip() and not line.lstrip().startswith("#")]
                self.assertRegex("\n".join(lines), r"(?s)^param\(.*\)$")
                self.assertIn("\nthrow 'PenType:", script)
                self.assertNotRegex("\n".join(lines), r"\n\$(?![A-Za-z]+\s*=\s*\(Join-Path)")

    def test_inno_configuration_stops_before_defining_a_package(self):
        path = pathlib.Path(__file__).resolve().parents[1] / "upstream/meltype/packaging/Meltype.iss"
        active = next(line for line in path.read_text(encoding="utf-8-sig").splitlines() if line.strip() and not line.startswith(";"))
        self.assertTrue(active.startswith('#error "PenType:'))
