# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 PenType Contributors
"""Windows の旧 Meltype 用インストール・更新・配布スクリプトが、何も変更せずに止まるかを確かめる。"""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

MELTYPE = Path(__file__).resolve().parents[1] / 'upstream' / 'meltype'
MESSAGE = 'PenType の Windows インストール・更新・配布はまだ準備中です。'
GUARD = f"[Console]::Error.WriteLine('{MESSAGE}')"

# 旧 Meltype のパス・識別子でインストール・更新・IME 登録・配布をするスクリプトと、実行時に渡す引数
LEGACY_SCRIPTS = {
    'Install-Meltype.ps1': [],
    'Build-Package.ps1': [],
    'packaging/install.ps1': [],
    'packaging/update.ps1': ['-Repository', 'yksr-melt/Meltype', '-CurrentVersion', '0.0.0', '-Directory', '{tmp}/update'],
    'packaging/setup-ime.ps1': ['-Source', '{tmp}/tip'],
    'packaging/meltype-ime.ps1': [],
    'native/tip/Register-Tip.ps1': ['-Unregister'],
}


def code_lines(path):
    """コメント・空行・param(...) を除いた、最初に実行される行の一覧。"""
    lines = path.read_text(encoding='utf-8-sig').splitlines()
    result, depth, in_param = [], 0, False
    for line in lines:
        stripped = line.strip()
        if not in_param and (not stripped or stripped.startswith('#')):
            continue
        if not in_param and not result and stripped.lower().startswith('param('):
            in_param = True
        if in_param:
            depth += stripped.count('(') - stripped.count(')')
            if depth <= 0:
                in_param = False
            continue
        result.append(stripped)
    return result


def find_powershell():
    for name in ('pwsh', 'powershell'):
        found = shutil.which(name)
        if found:
            return found
    return None


class WindowsLegacyScriptTests(unittest.TestCase):
    def test_guard_runs_before_anything_else(self):
        for rel in LEGACY_SCRIPTS:
            with self.subTest(script=rel):
                lines = code_lines(MELTYPE / rel)
                self.assertEqual([GUARD, 'exit 1'], lines[:2])

    def test_installer_script_refuses_to_install(self):
        text = (MELTYPE / 'packaging/Meltype.iss').read_text(encoding='utf-8-sig')
        code = text.split('[Code]', 1)[1]
        first = code[:code.index('end;')]
        self.assertIn('function InitializeSetup(): Boolean;', first)
        self.assertIn(MESSAGE, first)
        self.assertIn('Result := False;', first)
        self.assertNotIn('Result := True', first)

    @unittest.skipUnless(find_powershell(), 'PowerShell が見つからない')
    def test_scripts_stop_without_touching_user_folders(self):
        powershell = find_powershell()
        for rel, args in LEGACY_SCRIPTS.items():
            # 止める行が無いスクリプトを実行すると、本物のインストール・登録・ダウンロードが走るので実行しない
            if code_lines(MELTYPE / rel)[:2] != [GUARD, 'exit 1']:
                with self.subTest(script=rel):
                    self.fail('止める行が無いので実行しません')
                continue
            with self.subTest(script=rel), tempfile.TemporaryDirectory() as tmp:
                env = {**os.environ, 'HOME': tmp, 'USERPROFILE': tmp, 'LOCALAPPDATA': tmp,
                       'APPDATA': tmp, 'TEMP': tmp, 'TMP': tmp}
                command = [powershell, '-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass',
                           '-File', str(MELTYPE / rel), *[a.replace('{tmp}', tmp) for a in args]]
                result = subprocess.run(command, env=env, capture_output=True, timeout=120)
                self.assertNotEqual(0, result.returncode)
                # 日本語は端末の文字コードで化けることがあるので、ASCII の部分で確かめる
                self.assertIn(b'PenType', result.stderr)
                # PowerShell 自体が AppData の下にキャッシュを作ることがあるので、スクリプトが作りうるものだけを見る
                created = [str(p.relative_to(tmp)) for p in Path(tmp).rglob('*')
                           if any(word in str(p.relative_to(tmp)).lower() for word in ('meltype', 'pentype', 'update', 'tip'))]
                self.assertEqual([], created)


if __name__ == '__main__':
    unittest.main()
