// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Security.Cryptography;
using Meltype.Config;

namespace Meltype.Tests;

internal static class ModelLibraryTests
{
    [Test]
    public static void ModelLibrary_ImportsAndDistinguishesTwoLocalModels()
    {
        var root = Path.Combine(Path.GetTempPath(), "pentype-models-" + Guid.NewGuid().ToString("N"));
        try
        {
            var library = new ModelLibrary(root);
            byte[] payload = new byte[128];
            "GGUF"u8.CopyTo(payload);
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
