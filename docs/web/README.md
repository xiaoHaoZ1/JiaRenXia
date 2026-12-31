# 家人侠网站：信息结构、界面与使用流程

版本：V1.2
日期：2026-10-18
状态：纯静态站点（`apps/web`），无后端、无账号体系。会员功能已整体下线（见 FAMILY_AFFAIRS 第 8 节留档）：买家中心、管理界面、`/membership` 页面与全部 `/api` 接口一并删除。

---

## 1. 原则

- 延续 App 的温暖、克制、可信赖（BRAND.md），面向普通家庭成员：中文、字大、按钮清楚、一屏只讲一件事。
- 手机与电脑都好用：手机单列，电脑最多两列；可点区域不小于 44×44 像素。
- **产品页面不出现技术术语**（不提 API、数据库、端口等）。
- **如实显示状态**：`src/site.ts` 里 `apkVersion` 留空时下载页写“尚未发布”、不放下载按钮。
- 不加载任何第三方脚本、字体、统计或广告；不收数据、不用 Cookie。

## 2. 视觉

- 设计方向“同一个家”：网站是 App 的延伸，视觉语言直接沿用 App，特色来自只有家人侠才有的元素（称谓、姓氏头像、生日提醒），而不是额外装饰。
- 颜色与 App 浅色方案对齐（`core/designsystem/.../ui/theme/Color.kt`、`Theme.kt`，2026-10-10 同步）：主色砖红 `#B4473C`，主色浅底 `#FBEAE7`，辅色暖棕 `#7D5A44`（浅底 `#F6EDE4`），第三色绿 `#57755B`（浅底 `#F1F6F2`），背景 `#FBF8F5`，卡片统一 `#FFFFFF`，描边 `#EFE7E1`，正文 `#1F1A17`，次要文字 `#7A6E68`，错误 `#BA1A1A`。系统深色模式时使用 App 深色方案（背景 `#17120F`，卡片 `#221A16`，描边 `#342A25`，次要文字 `#BCAAA3`，主色 `#FFB4A7`，主色浅底 `#3A2420`）。变量统一定义在 `apps/web/src/styles.css` 的 `:root`。
- 页头为与背景同色的平底（取消渐变），页头半透明磨砂效果保留。
- 沿用 App 造型：写着姓氏的圆形头像 + 侧别色环（父系砖红、母系绿、配偶侧棕）、灰色称谓小字、日历日期块、白底描边卡片（无阴影，圆角 14px）；选中态用淡主色底（与 App 筛选胶囊一致）。
- 图标为站内自绘的线性 SVG（`apps/web/src/icons.tsx`），不引第三方图标库。
- 字体使用系统中文字体（不下载网络字体），正文 17px 起，行高 1.7。页脚落款“献给每一位有孝心的人。”用系统楷体（没有时回落），只用在这一句。
- 首页标题和说明按标点拆成短语换行，避免句中断开或末尾单独剩一个字。
- 帮助页的截图由 `ReadmeShotsTest` 的 web* 用例（`-PwebShots=true`）直接渲染到 `apps/web/src/assets/shots/`：中文合成姓名、全员健在、家书界面（README 仍用英文名版本）；App 界面有明显变化时重跑。不得使用真机截图或真实家庭数据。
- 首页走深色滚动叙事（2026-12-31 改版）：开场在近黑底上逐字打出几个家常问题（想不起打电话、忘记生日、记不清爸妈的药、缴费认证没人记），「跳过」可直达产品揭示；揭示后主标题为品牌主宣传语，滚动时三张真实界面（近期关怀首页、家事时间线、关系图）随文案切换；下方是四张功能卡（联系提醒、生日纪念日、家庭事项与微信转发、用药档案）、免费/离线/本机承诺和下载引导。完整支持 `prefers-reduced-motion`（跳过逐字与滚动固定，改成静态列表）。点「看看怎么转发」仍跳到帮助页的 `#share-task` 锚点。
- 网站和 Android 共用红毛衣一家人的插画原稿（`assets/brand/logo.png`）。`npm run brand-images` 从原稿生成 `assets/brand/logo.svg`、站点标志和 Android 自适应图标前景。Android 只提供彩色图标，不生成系统单色主题图标。
- 品牌位图由 `apps/web/scripts/brand-images.mjs` 用 Playwright + 本机 Edge 渲染，产物入库在 `public/`：分享封面 `og-cover.png`（1200×630，设计稿是 `scripts/og-cover.html`）、`apple-touch-icon.png`（180×180，不透明，iOS 自己裁圆角）、`favicon-32.png` 与 `favicon.ico`（透明底）。**不参与 `npm run build`**，改了设计稿或标志才手动跑 `npm run brand-images`。
- 尊重“减少动态效果”系统设置（浮动卡片、碰一碰插画等动画全部停止）；有清晰的键盘焦点样式。

## 3. 站点结构

全部为公共页面，无需登录。

| 路径 | 页面 | 内容 |
|---|---|---|
| `/` | 首页 | 深色开场逐字提问后揭示品牌与「该惦记的人、该办的事，都替你记着。」，主按钮下载安卓版，次链接看使用指南。滚动叙事依次展示近期关怀首页、家事时间线、关系图三张真实截图；随后四张功能卡介绍联系提醒与回家看看、生日纪念日、家庭事项与微信转发（链接到 `/help#share-task`）、用药档案与本人按时吃，免费/离线/无广告/资料本机承诺，下载引导与守护家人侠入口。 |
| `/download` | 下载 | 主卡（≥720px 左内容右二维码两列，窄屏单列藏二维码）：版本、大小、「下载安装包」主按钮（链接到下载服务 `dl.jiarenxia.com/jiarenxia-<版本>.apk`，带 `?src=` 匿名来源参数，宣传内容可用白名单查询参数如 `?src=xhs-call` 按天汇总次数，不使用 Cookie 或用户级埋点）、「复制本页链接」、GitHub Release 备用下载链接（`site.ts` 的 `apkGithubUrl`，留空不显示；App 内更新仍走下载服务）、桌面二维码（`/qr-download.svg` 指向本页）与本版更新说明（仅中文页折叠展示 `apkNotes`）；下方「第一次安装，照着做」步骤卡；「装不上、有问题？」QQ 群求助卡（群号复制 + 加群链接 + 二维码，<720px 藏二维码）；收起的「其他版本与校验值」区：正式版 SHA-256、测试版与演示版（`APK_BETA`/`APK_DEMO`，`version` 为空显示“暂无”）。微信内显示「在浏览器打开」提示条并把主下载按钮拦成说明弹窗（不跳转）；所有指向 `dl.jiarenxia.com` 与 GitHub 备用包的链接带 `rel="nofollow noopener"`（避免爬虫顺着链接下安装包刷高下载统计）。`apkVersion` 为空时主卡只显示“尚未发布”与系统要求（Android 8.0 及以上） |
| `/shouhuxia` | 守护家人侠 | 守护家人侠单品宣传页：① 首屏 kicker「守护家人侠 · 装在长辈手机上的守夜人」、h1「手机太久没人动，它会替 TA 喊你。」、CSS 画的响铃确认手机与浮动卡；② 工作原理四步（锁屏计时 → 响铃确认 → 群发短信 → 按序拨号）；③ 功能清单（紧急联系人 1–3 位 / 夜间免打扰 / 每日平安短信 / 四步向导与实机演练）；④「丑话说在前面」能力边界卡；⑤ 下载卡（版本/大小/系统要求/SHA-256 + 下载按钮 + 二维码 + 安装步骤）；⑥ 隐私三点。应用信息在 `src/site.ts` 的 `SHOUHUXIA`。旧地址 `/extensions` 由 `_redirects` 301 到本页 |
| `/help` | 帮助 | 图文教程覆盖家庭页、人物详情与拨号、家事提醒及关系图。微信转发说明在 `#share-task`。可交互关系图在 `#family-graph-demo`，称谓查询在 `#kinship`。下方提供字号、换机、常见问题与反馈方式。 |
| `/privacy` | 隐私政策（草稿） | 家庭资料只存手机本地；本站为纯静态页面、不收数据不用 Cookie；页首标明“草稿，尚未经过法律或合规审核” |
| `/terms` | 用户协议（草稿） | 全部功能免费、打赏自愿不影响功能；同样标明草稿 |
| 其他 | 找不到页面 | 返回首页链接；未知路径由 serve.mjs 以 404 状态返回预渲染的 404.html |

页头：标志与“家人侠”、首页 / 下载 / 守护家人侠 / 帮助 / 支持作者（页链接当前页为粉色胶囊；“支持作者”是按钮不是页面，点开打赏弹窗）。手机上折叠为菜单按钮，各项直接排成一列。
页脚：标志与落款、隐私政策、用户协议、联系邮箱、QQ 群链接（`site.ts` 的 `qqGroupUrl`）；内容不足一屏时页脚贴底。

## 4. 打赏

- 入口只有一处：导航「支持作者」按钮，打开弹窗（通用 `Modal`）。
- 文案口径：家人侠完全免费、所有功能开放；打赏是对作者的自愿支持，不影响任何功能。
- 收款码是公共静态资源，与仓库外源文件 （本机离线备份目录，公开快照不含） 同步。

## 5. 技术说明（开发者）

- React + TypeScript + Vite（纯前端构建，无服务端）；SPA 路由：`/ /download /shouhuxia /help /privacy /terms` 与 `*` 兜底。
- 构建分三步（`npm run build`）：① `vite build` 出浏览器产物；② `vite build --ssr src/entry-server.tsx` 出临时的 `dist-ssr/`；③ `node scripts/prerender.mjs` 把每个路由渲染成带正文的静态 HTML，并生成 `sitemap.xml`，最后删掉 `dist-ssr/`。详见第 6 节。
- 站点常量集中在 `src/site.ts`（联系邮箱、正式版与测试/演示渠道 `APK_BETA`/`APK_DEMO`、守护家人侠 `SHOUHUXIA`，各含版本/大小/SHA-256/下载地址；正式版另有 `apkGithubUrl` 指向 GitHub Release 备用包，与 `apkVersion` 一致、留空不显示）；APK 文件本身放下载服务 `dl.jiarenxia.com`（R2 桶）与 GitHub Release，不入库。
- 部署：任意静态托管即可。产物里每个路由都有自己的 `index.html`（`/help` → `dist/help/index.html`），托管方只要支持目录默认页就行；未知路径应以 **404 状态**返回 `dist/404.html`（它同样带前端路由，页面上显示“找不到这个页面”）。
- 浏览器验证：Playwright（本机 Microsoft Edge，手机与电脑两种尺寸），`npm run e2e` 自动 `build` 后用**生产同款的 `serve.mjs`**（4173）起服务，这样预渲染页面与 404 状态码的行为和线上一致。这是响应式浏览器测试，**不是真机测试**。

## 6. 搜索引擎收录（SEO）

目标：百度、Google、Bing 搜“家人侠”“jiarenxia”能找到本站。

- **预渲染是前提**。站点是前端渲染的 SPA，直接抓取只能拿到空的 `<div id="root">`。Google 还能执行 JS，百度和 Bing 基本不行。因此构建时就把 HTML 渲染好（`scripts/prerender.mjs`），抓取方拿到的是完整正文；浏览器端 `main.tsx` 检测到 `#root` 已有内容就走 `hydrateRoot`，不会白屏闪烁。
- **元数据唯一事实来源是 `src/seo.ts`**：每页的 title、description、sitemap 权重、canonical 与 JSON-LD 都在这里。预渲染脚本、`sitemap.xml`、客户端路由切换（`src/head.ts`）、e2e 断言全都读它，改文案只改这一个文件。
- 客户端切换页面时由 `src/head.ts` **改写**已有的 head 标签而不是新增，避免出现两个 `<title>`。
- `public/robots.txt` 放行全站并声明 `Sitemap:`；`sitemap.xml` 由构建生成，`lastmod` 取构建日期。
- 分享卡片：每页都带 `og:image`（指向 `og-cover.png`）与 `twitter:card=summary_large_image`，往知乎、酷安、微信、QQ 发链接时有缩略图。站点图标同时提供 SVG 与位图（`favicon.ico`/`apple-touch-icon.png`）——百度、360、微信不认 SVG favicon，只给 SVG 会在搜索结果里空白。预渲染脚本会校验这几个文件确实存在，缺了直接让构建失败。
- **没有加 `FAQPage` 结构化数据**（评估后主动放弃）：Google 自 2023 年起把 FAQ 富媒体结果限定给政府、医疗类权威站点，普通站点标了也不展示；百度不读 schema.org 的 FAQPage，它走自己平台的结构化数据提交。加了只是增加维护负担。
- JSON-LD 声明 `SoftwareApplication`（免费、Android、下载地址）与 `WebSite`（alternateName 含 `jiarenxia`），帮助搜索引擎把“家人侠”认成一个 App——这个词同时是《速度与激情》的网络梗，竞争不小。
- **Cloudflare 的坑（最关键）**：Cloudflare 的「托管 robots.txt」/「Block AI bots」会把 Baiduspider 当成 AI 爬虫，既在 robots.txt 里加 `User-agent: Baiduspider / Disallow: /`，又在边缘直接 403 掉百度蜘蛛（实测：Baiduspider UA 返回 403，Googlebot UA 返回 200）。**必须在 Cloudflare 后台 Security → Configure AI bot policies 关掉（Training 设为 Allow、关掉 Bot Preference Sync）**，否则站内做什么都没用。2026-10-09 已按此处理，现在 Baiduspider UA 返回 200、robots.txt 里不再有 Cloudflare 托管内容；百度抓取诊断也已抓取成功（首次报「DNS 无法解析 IP」是百度自己的解析缓存没刷新，在该页点「报错」后恢复）。
- 收录提交：百度搜索资源平台（ziyuan.baidu.com，站点验证文件放 `public/`）、Google Search Console、Bing 网站管理员工具；三家都提交 `https://jiarenxia.com/sitemap.xml`。Google/Bing 建议用 DNS TXT 验证（域名 DNS 在 Cloudflare，最省事）。
- e2e 的 `e2e/seo.spec.ts` 守着这些结论：robots/sitemap 内容、每页静态 HTML 的 title/description/canonical/正文、未知地址的 404 与 noindex、hydrate 无控制台报错。

## 官网色板（2026-10-21 温馨化改版）

官网背景类 token 比 App 更暖：`--bg #fdf8f2`、`--surface #f8ece1`、`--surface-high #f3e3d5`、`--border #f0e2d5`、`--primary-bg #fcebe5`、`--secondary-bg #f8eee3`、`--radius 18px`；新增装饰用 `--warm #f6dcc8` / `--warm-bg #fdf0e6`（深色 `#4a3426` / `#2a1f19`）。品牌主色不变。

官网固定浅色主题（2026-10-22 用户决定）：`:root` 设 `color-scheme: light`，无 `@media (prefers-color-scheme: dark)` 规则；深色 token 已删。
