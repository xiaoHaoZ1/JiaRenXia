// 从 assets/brand 的彩色和单色原稿生成分享封面、站点和 Android 图标。
//
// 为什么要位图：站点原本只有 favicon.svg，而百度、360、微信、QQ 这些平台不认 SVG
// 图标，搜索结果和分享卡片里会是空白；分享链接也没有缩略图。
//
// 这是一次性脚本，不参与 npm run build——产物在 public/ 和 Android 的 drawable-nodpi 下。改了设计稿
// （scripts/og-cover.html）或品牌标志之后，手动重跑：
//     npm run brand-images
// 依赖本机 Edge（与 Playwright 自检同一个浏览器），不下载额外浏览器。

import { readFileSync, writeFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { chromium } from "@playwright/test";

const HERE = resolve(fileURLToPath(import.meta.url), "..");
const PUBLIC = join(resolve(HERE, ".."), "public");

const BRAND = resolve(HERE, "../../../assets/brand");
const original = readFileSync(join(BRAND, "logo.png"));
const monochrome = readFileSync(join(BRAND, "monochrome.svg"), "utf8");

function iconHtml(size, svg) {
  return `<style>body{margin:0}svg{display:block;width:${size}px}</style>${svg}`;
}

/** 把 PNG 原样包进 ICO 容器（Vista 起支持 PNG 格式的图标条目）。 */
function pngToIco(png, size) {
  const header = Buffer.alloc(6);
  header.writeUInt16LE(0, 0); // 保留位
  header.writeUInt16LE(1, 2); // 类型：1 = 图标
  header.writeUInt16LE(1, 4); // 条目数
  const entry = Buffer.alloc(16);
  entry.writeUInt8(size >= 256 ? 0 : size, 0); // 宽（256 记作 0）
  entry.writeUInt8(size >= 256 ? 0 : size, 1); // 高
  entry.writeUInt8(0, 2);  // 调色板颜色数
  entry.writeUInt8(0, 3);  // 保留位
  entry.writeUInt16LE(1, 4);  // 颜色平面
  entry.writeUInt16LE(32, 6); // 位深
  entry.writeUInt32LE(png.length, 8);
  entry.writeUInt32LE(22, 12); // 图像数据偏移 = 6 + 16
  return Buffer.concat([header, entry, png]);
}

const browser = await chromium.launch({ channel: "msedge" });
const page = await browser.newPage({ deviceScaleFactor: 1 });
const written = [];

async function shootHtml(html, width, height, omitBackground) {
  await page.setViewportSize({ width, height });
  await page.setContent(html, { waitUntil: "load" });
  await page.evaluate(() => Promise.all([...document.querySelectorAll("image")].map(art => art.decode())));
  return page.screenshot({ type: "png", omitBackground });
}

// 所有彩色尺寸都从同一张原画直接缩放，不经过网站压缩图。
const square = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
  <image width="100" height="100" href="data:image/png;base64,${original.toString("base64")}"/>
</svg>`;
const small = await page.evaluate(async (src) => {
  const image = new Image();
  image.src = src;
  await image.decode();
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = 256;
  const context = canvas.getContext("2d");
  context.imageSmoothingQuality = "high";
  context.drawImage(image, 0, 0, 256, 256);
  return canvas.toDataURL("image/webp", 0.92);
}, "data:image/png;base64," + original.toString("base64"));
const favicon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
  <clipPath id="tile"><rect width="100" height="100" rx="23"/></clipPath>
  <image clip-path="url(#tile)" width="100" height="100" href="${small}"/>
</svg>\n`;
writeFileSync(join(BRAND, "logo.svg"), favicon);
writeFileSync(join(PUBLIC, "favicon.svg"), favicon);

// 1) 分享封面：用独立设计稿 scripts/og-cover.html
await page.setViewportSize({ width: 1200, height: 630 });
await page.goto(pathToFileURL(join(HERE, "og-cover.html")).href, { waitUntil: "load" });
writeFileSync(join(PUBLIC, "og-cover.png"), await page.screenshot({ type: "png" }));
written.push("og-cover.png (1200×630)");

// 2) iOS 添加到主屏幕用的图标：必须不透明，系统自己裁圆角
writeFileSync(
  join(PUBLIC, "apple-touch-icon.png"),
  await shootHtml(iconHtml(180, square), 180, 180, false)
);
written.push("apple-touch-icon.png (180×180)");

// 3) 位图 favicon：透明底，与 favicon.svg 保持一致
const favicon32 = await shootHtml(iconHtml(32, favicon), 32, 32, true);
writeFileSync(join(PUBLIC, "favicon-32.png"), favicon32);
writeFileSync(join(PUBLIC, "favicon.ico"), pngToIco(favicon32, 32));
written.push("favicon-32.png (32×32)", "favicon.ico");

// Android 自适应图标的 108 dp 画布中，中心 72 dp 用于桌面展示。
const drawable = resolve(HERE, "../../android/app/src/main/res/drawable-nodpi");
for (const [kind, svg] of [["foreground", square], ["monochrome", monochrome]]) {
  const html = iconHtml(288, svg) + "<style>body{padding:72px}</style>";
  writeFileSync(join(drawable, "ic_launcher_" + kind + ".png"),
    await shootHtml(html, 432, 432, true));
}
written.push("Android 自适应前景与单色图标 (432×432)");
await browser.close();
console.log(`品牌图生成完成：\n  ${written.join("\n  ")}`);
