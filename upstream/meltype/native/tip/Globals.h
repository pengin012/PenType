// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
//
// Meltype IME (TSF のテキストサービス) の共通の定義。

#pragma once

#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#include <msctf.h>
#include <ctffunc.h>
#include <olectl.h>
#include <string>
#include <vector>

namespace meltype {

// テキストサービスの CLSID (COM のクラス)
// {932A663E-B7F9-4685-AFB3-86865E4ADFA7}
inline constexpr CLSID CLSID_TextService = {0x932a663e, 0xb7f9, 0x4685, {0xaf, 0xb3, 0x86, 0x86, 0x5e, 0x4a, 0xdf, 0xa7}};

// 日本語のキーボードとしてのプロファイル
// {E8A22712-0DA4-45B6-9E66-180B05159F14}
inline constexpr GUID GUID_Profile = {0xe8a22712, 0x0da4, 0x45b6, {0x9e, 0x66, 0x18, 0x0b, 0x05, 0x15, 0x9f, 0x14}};

// 下線の種類: 打っている途中 / 変換した文節 / 選んでいる文節
// {55172BA2-40CC-4D00-B41B-B132AC8EA03D}
inline constexpr GUID GUID_AttrInput = {0x55172ba2, 0x40cc, 0x4d00, {0xb4, 0x1b, 0xb1, 0x32, 0xac, 0x8e, 0xa0, 0x3d}};
// {3F4A7F7D-37B1-4D76-8FAE-B2C9C2329DAC}
inline constexpr GUID GUID_AttrConverted = {0x3f4a7f7d, 0x37b1, 0x4d76, {0x8f, 0xae, 0xb2, 0xc9, 0xc2, 0x32, 0x9d, 0xac}};
// {5A0CC367-E666-44D3-A9DC-066A6F212B32}
inline constexpr GUID GUID_AttrTarget = {0x5a0cc367, 0xe666, 0x44d3, {0xa9, 0xdc, 0x06, 0x6a, 0x6f, 0x21, 0x2b, 0x32}};

inline constexpr LANGID kLangId = MAKELANGID(LANG_JAPANESE, SUBLANG_JAPANESE_JAPAN);
inline constexpr wchar_t kDisplayName[] = L"PenType";

extern HINSTANCE g_module;

// ---- stub (MeltypeTip.dll) と impl (MeltypeTipImpl.dll) の ABI ----
// プロセスに残った古い stub が、新しい impl をロードする。
// stub は、impl の MeltypeTipAbi が自分の kStubImplAbi と一致したときだけ MeltypeTipCreate を呼ぶ。一致しなければ、プロセスを再起動するまで、そのプロセスの impl は差し替わらない

// MeltypeTipCreateFn・kStubImplStale を変更したら上げる
inline constexpr UINT kStubImplAbi = 1;

// impl がエクスポートする関数 MeltypeTipAbi。impl の kStubImplAbi を返す。どの版の stub からも呼ぶので、シグネチャを変更しない
using MeltypeTipAbiFn = UINT(STDAPICALLTYPE*)();

// impl がエクスポートする関数 MeltypeTipCreate。stub: kStubImplStale の送信先のウィンドウ
using MeltypeTipCreateFn = HRESULT(STDAPICALLTYPE*)(HWND stub, ITfTextInputProcessorEx** service);

// impl が stub のウィンドウに PostMessage する: Meltype.exe が {"stale":true} を返した
inline constexpr UINT kStubImplStale = WM_APP + 1;

// 文字コードの変換
std::string ToUtf8(const std::wstring& text);
std::wstring FromUtf8(const std::string& text);

// デバッグ用のログ (%LOCALAPPDATA%\PenType\tip.log、PENTYPE_TIP_LOG=1 のときだけ)
void TipLog(const wchar_t* format, ...);

}  // namespace meltype
