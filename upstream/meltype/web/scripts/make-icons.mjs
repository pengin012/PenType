// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

// サイトの apple-touch-icon.png を public/favicon.svg から作る。
// Chrome / Edge / Chromium の場所は CHROMIUM_PATH で指定できる。
// PenType のアプリアイコンは tools/draw-pentype-icon.swift を使う。

import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const { chromium } = await import("playwright-core");

const candidates = [
  process.env.CHROMIUM_PATH,
  "C:/Program Files/Google/Chrome/Application/chrome.exe",
  "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  "/usr/bin/chromium",
  "/usr/bin/google-chrome",
].filter(Boolean);
const executablePath = candidates.find((path) => existsSync(path));

const svg = readFileSync(join(here, "..", "public", "favicon.svg"), "utf8");
const browser = await chromium.launch(executablePath ? { executablePath } : {});
const page = await browser.newPage({ deviceScaleFactor: 1 });

async function render(size, { pad = 0, background = null } = {}) {
  const body = svg.replace("<svg ", `<svg width="${size - 2 * pad}" height="${size - 2 * pad}" `);
  await page.setViewportSize({ width: size, height: size });
  await page.setContent(
    `<html><body style="margin:0;background:${background ?? "transparent"}">` +
      `<div style="padding:${pad}px;width:${size - 2 * pad}px;height:${size - 2 * pad}px;line-height:0">${body}</div></body></html>`,
  );
  return page.screenshot({ omitBackground: !background, clip: { x: 0, y: 0, width: size, height: size } });
}

const touchIcon = await render(180, { pad: 14, background: "#f5f9ff" });
writeFileSync(join(here, "..", "public", "apple-touch-icon.png"), touchIcon);
await browser.close();
