// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Buffers.Binary;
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
                if (File.ReadAllLines(Path.Combine(directory, Metadata)) is [var name, var digest] && IsSha256(digest))
                    entries.Add(new Entry(id, name, digest));
            }
            catch (Exception ex) when (DataFile.IsFileError(ex)) { }
        }
        return entries.OrderBy(e => e.Name, StringComparer.CurrentCulture).ToArray();
    }

    private static bool IsSha256(string digest) => digest.Length == 64 && digest.All(char.IsAsciiHexDigit);

    public async Task<bool> VerifyAsync(Entry entry, CancellationToken cancellationToken = default)
    {
        if (PathFor(entry.Id) is not { } path || !IsSha256(entry.Sha256))
            throw new InvalidDataException("取り込んだモデルの識別子または SHA-256 が無効です。");
        await using var input = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read, 1024 * 1024,
            FileOptions.Asynchronous | FileOptions.SequentialScan);
        var digest = await SHA256.HashDataAsync(input, cancellationToken).ConfigureAwait(false);
        return string.Equals(entry.Sha256, Convert.ToHexStringLower(digest), StringComparison.OrdinalIgnoreCase);
    }

    public async Task<Entry> ImportAsync(Stream source, string displayName, string? expectedSha256 = null,
        CancellationToken cancellationToken = default)
    {
        expectedSha256 = expectedSha256?.Trim();
        if (!string.IsNullOrEmpty(expectedSha256) && !IsSha256(expectedSha256))
            throw new InvalidDataException("SHA-256 は 64 桁の 16 進数で指定してください。");
        var name = string.Concat(displayName.Where(c => !char.IsControl(c))).Trim();
        if (name.Length == 0) name = "GGUF";
        if (name.Length > 120) name = name[..120];
        var header = new byte[24];
        await source.ReadExactlyAsync(header, cancellationToken);
        if (!header.AsSpan(0, 4).SequenceEqual("GGUF"u8)) throw new InvalidDataException("GGUF のモデルファイルを選んでください。");
        if (BinaryPrimitives.ReadUInt32LittleEndian(header.AsSpan(4)) is not (2 or 3) ||
            BinaryPrimitives.ReadUInt64LittleEndian(header.AsSpan(8)) == 0)
            throw new InvalidDataException("GGUF v2 または v3 のモデルファイルを選んでください。");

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
            if (!string.IsNullOrEmpty(expectedSha256) && !string.Equals(expectedSha256, digest, StringComparison.OrdinalIgnoreCase))
                throw new InvalidDataException($"SHA-256 が一致しません。選んだファイルの SHA-256 は {digest} です。");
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
