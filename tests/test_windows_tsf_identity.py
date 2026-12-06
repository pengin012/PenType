# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
from pathlib import Path
import re
import unittest
from uuid import UUID


ROOT = Path(__file__).resolve().parents[1] / 'upstream' / 'meltype'
NATIVE = ROOT / 'native' / 'tip'
SERVER = ROOT / 'src' / 'Meltype.Windows' / 'Tip' / 'TipServer.cs'


class WindowsTsfIdentityTests(unittest.TestCase):
    def test_registered_identifiers_match_native_and_managed_code(self):
        header = (NATIVE / 'Globals.h').read_text(encoding='utf-8')
        server = SERVER.read_text(encoding='utf-8')
        legacy = {'417D801B-A9BD-4C26-BD16-356A825A6998', '21F643F4-72D5-4946-BF70-0A126AB52D05'}
        for cpp_name, cs_name in [('CLSID_TextService', 'TextServiceClsid'), ('GUID_Profile', 'TextServiceProfile')]:
            match = re.search(rf'\b{cpp_name}\s*=\s*\{{([^;]+)\}};', header)
            self.assertIsNotNone(match)
            numbers = [int(value, 16) for value in re.findall(r'0x[0-9a-f]+', match[1])]
            native = UUID(fields=(*numbers[:5], int.from_bytes(bytes(numbers[5:]), 'big')))
            managed = re.search(rf'{cs_name}\s*=\s*"([0-9A-F-]+)"', server)
            self.assertIsNotNone(managed)
            self.assertEqual(UUID(managed[1]), native)
            self.assertNotIn(managed[1], legacy)

    def test_pipe_and_message_window_are_separate_from_meltype(self):
        server = SERVER.read_text(encoding='utf-8')
        pipe = (NATIVE / 'Pipe.cpp').read_text(encoding='utf-8')
        service = (NATIVE / 'TextService.cpp').read_text(encoding='utf-8')
        self.assertIn('PenType.Tip.', pipe)
        self.assertIn('PenType.Tip.', server)
        self.assertIn('"PenType.Tip.Messages"', service)
        self.assertIn('"PenType.Tip.Messages"', server)
        self.assertNotIn('Meltype.Tip.', pipe + service + server)
