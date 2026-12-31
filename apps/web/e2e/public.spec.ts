import { expect, test } from "@playwright/test";
import { existsSync } from "node:fs";
import { join } from "node:path";
import { SITE } from "../src/site";
import { ROOT, shot } from "./helpers";

// 公共页面、导航、支持作者弹窗、直接访问、未知页面。

test("公共页面与导航", async ({ page }, testInfo) => {
  await page.goto("/");
  await expect(page.locator(".family-intro-question")).toBeVisible();
  const skip = page.getByRole("button", { name: "跳过" });
  if (await skip.isVisible()) await skip.click();
  await expect(page.getByRole("heading", { name: /认全家族所有人/, level: 1 })).toBeVisible();
  await shot(page, testInfo, "home");
  await page.getByRole("link", { name: "看看怎么转发" }).click();
  await expect(page).toHaveURL(/\/help#share-task$/);
  await expect(page.getByRole("heading", { name: "把微信消息记成家事" })).toBeInViewport();

  for (const [path, heading] of [
    ["/download", "下载"],
    ["/shouhuxia", /它会替/],
    ["/help", "帮助"],
    ["/privacy", "隐私政策"],
    ["/terms", "用户协议"],
  ] as const) {
    await page.goto(path);
    await expect(page.getByRole("heading", { name: heading }).first()).toBeVisible();
    await shot(page, testInfo, `public-${path.slice(1)}`);
  }

  // 点击导航回家
  await page.getByRole("link", { name: "家人侠", exact: true }).first().click();
  await expect(page).toHaveURL(/\/$/);
});

test("导航「支持作者」点开是收款码", async ({ page, isMobile }, testInfo) => {
  await page.goto("/");
  const nav = page.getByRole("navigation", { name: "主导航" });
  if (isMobile) {
    // 手机端折叠菜单里直接列出
    await page.getByRole("button", { name: "展开菜单" }).click();
  }
  const support = nav.getByRole("button", { name: "支持作者" });
  await expect(support).toBeVisible();
  await support.click();
  const dialog = page.getByRole("dialog", { name: "支持作者" });
  await expect(dialog).toBeVisible();
  await expect(dialog.getByRole("img", { name: /收款码/ })).toBeVisible();
  await shot(page, testInfo, "donate-modal");
  await dialog.getByRole("button", { name: "关闭" }).click();
  await expect(dialog).toBeHidden();
});

test("手机菜单折叠/展开", async ({ page, isMobile }, testInfo) => {
  test.skip(!isMobile, "仅手机项目");
  await page.goto("/");
  const btn = page.getByRole("button", { name: "展开菜单" });
  await expect(btn).toBeVisible();
  await btn.click();
  const nav = page.getByRole("navigation", { name: "主导航" });
  await expect(nav.getByRole("button", { name: "支持作者" })).toBeVisible();
  await shot(page, testInfo, "mobile-menu-open");
  await nav.getByRole("link", { name: "帮助", exact: true }).click();
  await expect(page.getByRole("heading", { name: "帮助", exact: true })).toBeVisible();
});

test("桌面导航不显示折叠按钮", async ({ page, isMobile }) => {
  test.skip(Boolean(isMobile), "仅桌面项目");
  await page.goto("/");
  await expect(page.getByRole("button", { name: "展开菜单" })).toBeHidden();
});

test("帮助页关系图可切换分支并查看人物称谓", async ({ page }, testInfo) => {
  await page.goto("/help#family-graph-demo");
  const demo = page.locator(".family-demo");

  const maternal = demo.getByRole("tab", { name: "母系", exact: true });
  await maternal.click();
  await expect(maternal).toHaveAttribute("aria-selected", "true");
  await expect(demo.getByText("当前查看 · 母系")).toBeVisible();

  await demo.getByRole("button", { name: "郭子兴，姥爷" }).click();
  await expect(demo.getByText("我 → 母亲的父亲")).toBeVisible();

  await demo.getByRole("tab", { name: "配偶父系", exact: true }).click();
  await expect(demo.getByRole("button", { name: "徐达，岳父" })).toBeVisible();
  await expect(demo.getByText("我 → 妻子的父亲")).toBeVisible();

  for (const branch of ["配偶父系", "配偶母系"] as const) {
    await demo.getByRole("tab", { name: branch, exact: true }).click();
    const [selfBox, wifeBox] = await Promise.all([
      demo.getByRole("button", { name: "朱棣，我" }).boundingBox(),
      demo.getByRole("button", { name: "徐皇后，妻子" }).boundingBox(),
    ]);
    expect(selfBox).not.toBeNull();
    expect(wifeBox).not.toBeNull();
    expect(selfBox?.y).toBe(wifeBox?.y);
  }
  await shot(page, testInfo, "interactive-family-graph");
});

test("直接访问与刷新", async ({ page }) => {
  for (const path of ["/", "/download", "/help"] as const) {
    const resp = await page.goto(path);
    expect(resp?.status()).toBe(200);
    await page.reload();
    expect(resp?.status()).toBe(200);
  }
});

test("未知页面显示找不到页面", async ({ page }, testInfo) => {
  // 未知地址由 serve.mjs 以 404 状态返回预渲染的 404.html，前端路由照常接管
  // （状态码本身在 e2e/seo.spec.ts 里断言）
  await page.goto("/no-such-page");
  await expect(page.getByRole("heading", { name: "找不到这个页面" })).toBeVisible();
  await shot(page, testInfo, "not-found");
});

test("下载地址与版本清单走 dl.jiarenxia.com", async ({ page, request }) => {
  // 下载页按钮 → 版本化地址 + src=web
  await page.goto("/download");
  const href = await page
    .getByRole("link", { name: /下载/ })
    .filter({ hasText: /APK|安装包|下载安装/ })
    .first()
    .getAttribute("href");
  expect(href ?? (await page.locator("a[href*='dl.jiarenxia.com']").first().getAttribute("href")))
    .toMatch(/^https:\/\/dl\.jiarenxia\.com\/jiarenxia-\d+\.\d+\.\d+\.apk\?src=web$/);

  // App 端更新清单 → dl 域名 + src=update
  const resp = await request.get("/jiarenxia-version.json");
  expect(resp.ok()).toBeTruthy();
  const manifest = await resp.json();
  expect(manifest.url).toMatch(/^https:\/\/dl\.jiarenxia\.com\/jiarenxia-/);
  expect(manifest.url).toContain("src=update");

  // Pages 附件随构建生成
  expect(existsSync(join(ROOT, "apps", "web", "dist", "_redirects"))).toBeTruthy();
  expect(existsSync(join(ROOT, "apps", "web", "dist", "_headers"))).toBeTruthy();
});

test("正式版另有 GitHub Release 备用下载链接", async ({ page }) => {
  for (const path of ["/download", "/en/download"] as const) {
    await page.goto(path);
    // 主下载按钮仍走 dl.jiarenxia.com
    const mainHref = await page
      .locator("a[href*='dl.jiarenxia.com/jiarenxia-']")
      .first()
      .getAttribute("href");
    const mainVersion = mainHref?.match(/jiarenxia-(\d+\.\d+\.\d+)\.apk/)?.[1];
    expect(mainVersion).toBeTruthy();

    // 备用链接恰好一个，版本号与主链接一致
    const mirrors = page.locator(
      "a[href*='github.com/xiaoHaoZ1/JiaRenXia/releases/download/']"
    );
    await expect(mirrors).toHaveCount(1);
    const mirrorHref = await mirrors.first().getAttribute("href");
    expect(mirrorHref).toMatch(
      /^https:\/\/github\.com\/xiaoHaoZ1\/JiaRenXia\/releases\/download\/v(\d+\.\d+\.\d+)\/jiarenxia-\1\.apk$/
    );
    expect(mirrorHref).toContain(`/v${mainVersion}/jiarenxia-${mainVersion}.apk`);
  }
});

test("宣传下载页把已知匿名来源带到安装包链接", async ({ page }) => {
  const sources = ["xhs-call", "xhs-kinship", "bili-story", "wx-video"];
  for (const source of sources) {
    await page.goto(`/download?src=${source}`);
    const link = page.locator("a[href*='dl.jiarenxia.com/jiarenxia-']").first();
    await expect(link).toHaveAttribute("href", new RegExp(`\\?src=${source}$`));
  }

  await page.goto("/download?src=unknown-campaign");
  await expect(page.locator("a[href*='dl.jiarenxia.com/jiarenxia-']").first())
    .toHaveAttribute("href", /\?src=web$/);
});

test("旧安装包路径 302 到下载服务", async ({ request }) => {
  const resp = await request.get("/jiarenxia.apk", { maxRedirects: 0 });
  expect(resp.status()).toBe(302);
  expect(resp.headers()["location"]).toMatch(
    /^https:\/\/dl\.jiarenxia\.com\/jiarenxia-\d+\.\d+\.\d+\.apk\?src=legacy$/
  );
});

test("帮助页有称谓演示", async ({ page }) => {
  await page.goto("/help");
  await expect(page.getByRole("heading", { name: /称谓怎么算/ })).toBeVisible();
  await page.getByRole("button", { name: "妻子的父亲" }).click();
  await expect(page.getByText("岳父")).toBeVisible();
});

test("系统深色模式下官网仍为浅色", async ({ page }) => {
  await page.emulateMedia({ colorScheme: "dark" });
  await page.goto("/");
  const bg = await page.evaluate(() => getComputedStyle(document.body).backgroundColor);
  // 默认「家书」主题，纸色底
  expect(bg).toBe("rgb(243, 237, 226)");
});

test("页脚有源代码链接", async ({ page }) => {
  await page.goto("/");
  const link = page.getByRole("link", { name: "源代码" });
  await expect(link).toHaveAttribute("href", "https://github.com/xiaoHaoZ1/JiaRenXia");
});

test("下载页结构：安装步骤、QQ 群与折叠区", async ({ page }) => {
  for (const [path, steps, joinName, moreSummary] of [
    ["/download", "第一次安装，照着做", "打开 QQ 加群", "其他版本与校验值"],
    ["/en/download", "First install: follow these steps", "Open QQ to join", "Other builds and checksums"],
  ] as const) {
    await page.goto(path);
    await expect(page.getByRole("heading", { name: steps })).toBeVisible();
    // QQ 群链接指向解码出的 qm.qq.com 加群地址
    await expect(
      page.getByRole("link", { name: joinName, exact: true })
    ).toHaveAttribute("href", SITE.qqGroupUrl);
    // 「其他版本与校验值」默认收起
    const more = page.locator("details.dl-more");
    await expect(more).toBeVisible();
    expect(await more.getAttribute("open")).toBeNull();
    await expect(more.locator("summary")).toHaveText(moreSummary);
    // 测试版链接在 DOM 里恰好一个
    await expect(page.locator("a[href*='jiarenxia-beta-']")).toHaveCount(1);
  }
});

test("微信内打开：提示条 + 拦截下载弹窗", async ({ browser }) => {
  const context = await browser.newContext({
    userAgent:
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) " +
      "AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 " +
      "MicroMessenger/8.0.50(0x18003236) NetType/WIFI Language/zh_CN",
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
    deviceScaleFactor: 2,
  });
  // 安全兜底：dl.jiarenxia.com 是下载计数服务，*.apk 是安装包——一律拦截
  await context.route("**/*", (route) => {
    const url = route.request().url();
    if (url.includes("dl.jiarenxia.com") || url.includes(".apk")) {
      return route.abort();
    }
    return route.continue();
  });
  const page = await context.newPage();
  try {
    await page.goto("/download");
    const banner = page.locator(".wx-banner");
    await expect(banner).toBeVisible();
    await expect(banner).toContainText("微信里不能直接下载安装包");

    // 点主下载按钮：弹「请用浏览器打开」，页面地址不变
    await page.getByRole("link", { name: "下载安装包" }).first().click();
    const dialog = page.getByRole("dialog", { name: "请用浏览器打开" });
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL(/\/download$/);
    await dialog.getByRole("button", { name: "知道了" }).click();
    await expect(dialog).toBeHidden();

    // 「其他版本与校验值」里的安装包链接同样被拦
    await page.locator("details.dl-more > summary").click();
    await page.getByRole("link", { name: "下载测试版" }).click();
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL(/\/download$/);
    await dialog.getByRole("button", { name: "知道了" }).click();
    await expect(dialog).toBeHidden();

    await page.getByRole("link", { name: "备用下载（GitHub）" }).click();
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL(/\/download$/);
    await dialog.getByRole("button", { name: "知道了" }).click();
    await expect(dialog).toBeHidden();

    // 守护家人侠页下载卡同样拦截
    await page.goto("/shouhuxia");
    await page.locator("#dl a[href*='dl.jiarenxia.com']").click();
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL(/\/shouhuxia$/);
  } finally {
    await context.close();
  }
});

test("首页开场逐字提问并揭示产品", async ({ page }) => {
  await page.goto("/");
  const question = page.locator(".family-intro-question");
  await expect(question).toBeVisible();
  await expect(question).toContainText("想给家里打个电话", { timeout: 6000 });
  await page.getByRole("button", { name: "跳过" }).click();
  await expect(page.getByRole("heading", { name: /认全家族所有人/, level: 1 })).toBeVisible();
  await expect(page.locator(".family-intro-reveal .family-home-download")).toBeVisible();
});

test("首页滚动切换产品界面", async ({ page }) => {
  await page.goto("/");
  const skip = page.getByRole("button", { name: "跳过" });
  if (await skip.isVisible()) await skip.click();
  await page.locator(".family-story").scrollIntoViewIfNeeded();
  const scrollStory = (ratio: number) => page.evaluate((r) => {
    const el = document.querySelector(".family-story") as HTMLElement;
    window.scrollTo(0, el.offsetTop + (el.offsetHeight - window.innerHeight) * r);
  }, ratio);
  await scrollStory(0.45);
  await expect(page.locator(".family-story-step.is-active")).toContainText("到日子，它自然会提醒你");
  await scrollStory(0.82);
  await expect(page.locator(".family-story-step.is-active")).toContainText("一大家子怎么称呼");
});

test("首页大标题两行各自单行不折行", async ({ page }) => {
  for (const viewport of [
    { width: 1440, height: 900 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(viewport);
    await page.goto("/");
    const skip = page.getByRole("button", { name: "跳过" });
    if (await skip.isVisible()) await skip.click();
    await page.locator(".family-intro.is-done").waitFor();
    const counts = await page
      .locator("#family-home-title .h1-line")
      .evaluateAll((els) => els.map((el) => {
        const range = document.createRange();
        range.selectNodeContents(el);
        return range.getClientRects().length;
      }));
    expect(counts).toEqual([1, 1]);
  }
});

test("安装包链接全部带 nofollow", async ({ page }) => {
  for (const path of ["/download", "/shouhuxia"] as const) {
    await page.goto(path);
    const links = page.locator("a[href*='dl.jiarenxia.com']");
    const n = await links.count();
    expect(n).toBeGreaterThan(0);
    for (let i = 0; i < n; i++) {
      const rel = await links.nth(i).getAttribute("rel");
      expect(rel, `${path} 第 ${i + 1} 个安装包链接`).toContain("nofollow");
    }
  }
});
