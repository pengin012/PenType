// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Text.Json.Serialization;
using Meltype.Config;

namespace Meltype.Composition;

public sealed record MacAppearance(
    bool Glass, bool Buttons, int BackgroundTransparency, int ButtonTransparency,
    int Highlight, int Refraction, int Radius, int Spacing, int Width,
    string Background, string Button, string Accent, string Ink)
{
    public static MacAppearance From(Settings settings) => new(
        settings.MacGlassBackground, settings.MacGlassButtons,
        Math.Clamp(settings.MacBackgroundTransparency, 0, 90), Math.Clamp(settings.MacButtonTransparency, 0, 90),
        Math.Clamp(settings.MacGlassHighlight, 0, 100), Math.Clamp(settings.MacGlassRefraction, 0, 100),
        Math.Clamp(settings.MacCandidateRadius, 4, 24), Math.Clamp(settings.MacCandidateSpacing, 0, 10),
        Math.Clamp(settings.MacCandidateWidth, 280, 720),
        settings.MacGlassBackgroundColor, settings.MacGlassButtonColor, settings.MacGlassAccentColor, settings.MacGlassTextColor);
}

[JsonSourceGenerationOptions(PropertyNamingPolicy = JsonKnownNamingPolicy.CamelCase)]
[JsonSerializable(typeof(MacAppearance))]
internal sealed partial class MacAppearanceJsonContext : JsonSerializerContext;
