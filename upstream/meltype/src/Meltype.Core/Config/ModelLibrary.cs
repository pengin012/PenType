// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Security.Cryptography;
using System.Text;

namespace Meltype.Config;

/// <summary>利用者が選んだ GGUF を PenType のデータフォルダーに保存する。</summary>
public sealed class ModelLibrary(string dataDirectory)
{
    public sealed record Entry(string Id, string Name, string Sha256);

    private readonly string _root = Path.Combine(dataDirectory, "models");
    private const string ModelFile = "model.gguf";
    private const string Metadata = "info.txt";

    public string? PathFor(string id) => Guid.TryParseExact(id, "N", out var guid)
        ? Path.Combine(_root, guid.ToString("N"), ModelFile) : null;

    public IReadOnlyList<Entry> List()
    {
        if (!Directory.Exists(_root)) return [];
        var entries = new List<Entry>();
        foreach (var directory in Directory.EnumerateDirectories(_root))
        {
            var id = Path.GetFileName(directory);
            if (PathFor(id) is not { } model || !File.Exists(model)) continue;
            try
            {
                if (File.ReadAllLines(Path.Combine(directory, Metadata)) is [var name, var digest] && digest.Length == 64)
                    entries.Add(new Entry(id, name, digest));
            }
            catch (Exception ex) when (DataFile.IsFileError(ex)) { }
        }
        return entries.OrderBy(e => e.Name, StringComparer.CurrentCulture).ToArray();
    }

    public async Task<Entry> ImportAsync(Stream source, string displayName, CancellationToken cancellationToken = default)
    {
        var name = string.Concat(displayName.Where(c => !char.IsControl(c))).Trim();
        if (name.Length == 0) name = "GGUF";
        if (name.Length > 120) name = name[..120];
        var header = new byte[24];
        await source.ReadExactlyAsync(header, cancellationToken);
        if (!header.AsSpan(0, 4).SequenceEqual("GGUF"u8)) throw new InvalidDataException("GGUF のモデルファイルを選んでください。");

        var id = Guid.NewGuid().ToString("N");
        var pending = Path.Combine(_root, $".import-{id}");
        Directory.CreateDirectory(pending);
        try
        {
            using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
            await using (var output = File.Create(Path.Combine(pending, ModelFile)))
            {
                hash.AppendData(header);
                await output.WriteAsync(header, cancellationToken);
                var buffer = new byte[1024 * 1024];
                int count;
                while ((count = await source.ReadAsync(buffer, cancellationToken)) > 0)
                {
                    hash.AppendData(buffer.AsSpan(0, count));
                    await output.WriteAsync(buffer.AsMemory(0, count), cancellationToken);
                }
            }
            var digest = Convert.ToHexStringLower(hash.GetHashAndReset());
            await File.WriteAllTextAsync(Path.Combine(pending, Metadata), $"{name}\n{digest}\n", Encoding.UTF8, cancellationToken);
            Directory.Move(pending, Path.Combine(_root, id));
            return new Entry(id, name, digest);
        }
        finally
        {
            if (Directory.Exists(pending)) Directory.Delete(pending, recursive: true);
        }
    }
}
