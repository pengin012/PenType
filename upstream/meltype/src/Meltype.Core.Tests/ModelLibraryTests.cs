// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Security.Cryptography;
using Meltype.Config;

namespace Meltype.Tests;

internal static class ModelLibraryTests
{
    private static byte[] FakeGguf()
    {
        var model = new byte[128];
        "GGUF"u8.CopyTo(model);
        model[4] = 3;
        model[8] = 1;
        return model;
    }

    [Test]
    public static void ModelLibrary_RechecksTheInstalledFileEvenWhenItsSizeIsUnchanged()
    {
        var root = Directory.CreateTempSubdirectory("pentype-models-verification-");
        try
        {
            var library = new ModelLibrary(root.FullName);
            var payload = FakeGguf();
            var entry = library.ImportAsync(new MemoryStream(payload), "試験モデル").GetAwaiter().GetResult();
            Assert.True(library.VerifyAsync(entry).GetAwaiter().GetResult(), "取り込んだ元の内容が一致する");
            payload[^1] ^= 1;
            File.WriteAllBytes(library.PathFor(entry.Id)!, payload);
            Assert.True(!library.VerifyAsync(entry).GetAwaiter().GetResult(), "同じ長さでも内容が変われば一致しない");
        }
        finally { root.Delete(recursive: true); }
    }

    [Test]
    public static void ModelLibrary_ImportsAndDistinguishesTwoLocalModels()
    {
        var root = Path.Combine(Path.GetTempPath(), "pentype-models-" + Guid.NewGuid().ToString("N"));
        try
        {
            var library = new ModelLibrary(root);
            var payload = FakeGguf();
            var first = library.ImportAsync(new MemoryStream(payload), "モデル A").GetAwaiter().GetResult();
            Assert.Equal(Convert.ToHexStringLower(SHA256.HashData(payload)), first.Sha256);
            payload[^1] = 1;
            var second = library.ImportAsync(new MemoryStream(payload), "モデル B").GetAwaiter().GetResult();
            Assert.True(first.Id != second.Id && first.Sha256 != second.Sha256, "別々のモデルとして識別する");
            Assert.True(File.ReadAllBytes(library.PathFor(second.Id)!).SequenceEqual(payload), "選んだモデルの内容を復元できる");
            Assert.True(library.List().SequenceEqual([first, second]), "両方のモデルが一覧に現れる");
            Assert.True(library.PathFor("../outside") is null, "モデル ID で外部パスを参照できない");
        }
        finally { if (Directory.Exists(root)) Directory.Delete(root, recursive: true); }
    }

    [Test]
    public static void ModelLibrary_InstallsOnlyIfExpectedChecksumMatches()
    {
        var root = Directory.CreateTempSubdirectory("pentype-models-checksum-");
        try
        {
            var library = new ModelLibrary(root.FullName);
            var payload = FakeGguf();
            var expected = Convert.ToHexString(SHA256.HashData(payload));
            using var valid = new MemoryStream(payload);
            var installed = library.ImportAsync(valid, "検証済みモデル", " " + expected + " ").GetAwaiter().GetResult();
            Assert.Equal(expected, installed.Sha256.ToUpperInvariant());

            payload[^1] ^= 1;
            using var changed = new MemoryStream(payload);
            try
            {
                library.ImportAsync(changed, "変更されたモデル", expected).GetAwaiter().GetResult();
                throw new InvalidOperationException("SHA-256 が違うモデルを取り込んだ");
            }
            catch (InvalidDataException ex)
            {
                Assert.True(ex.Message.Contains("SHA-256 が一致しません", StringComparison.Ordinal), ex.Message);
            }
            Assert.True(library.List().SequenceEqual([installed]), "検証を通ったモデルだけを残す");
            Assert.Equal(1, Directory.GetDirectories(Path.Combine(root.FullName, "models")).Length);
        }
        finally { root.Delete(recursive: true); }
    }

    [Test]
    public static void ModelLibrary_InvalidFileDoesNotInstallAModel()
    {
        var root = Path.Combine(Path.GetTempPath(), "pentype-models-" + Guid.NewGuid().ToString("N"));
        var library = new ModelLibrary(root);
        try
        {
            library.ImportAsync(new MemoryStream(new byte[32]), "Not a model").GetAwaiter().GetResult();
            throw new InvalidOperationException("モデルではないファイルを取り込んだ");
        }
        catch (InvalidDataException) { }
        Assert.True(!Directory.Exists(root), "無効な取り込みでデータを残さない");
    }
}
