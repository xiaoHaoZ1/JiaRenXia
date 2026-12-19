// 站点常量：本站为纯静态页面，部署在 Cloudflare Pages。发新版 APK 时更新
// 这里的版本，并把安装包按「名字-版本.apk」上传到 R2 桶 jrx-download
//（wrangler r2 object put，见 docs/deployment/LOCAL_WINDOWS.md）；
// 正式包还要用 gh release create v<版本> 传到 GitHub Release 并更新 apkGithubUrl。

export const DOWNLOAD_BASE = "https://dl.jiarenxia.com";

export const SITE = {
  contactEmail: "2107290326@qq.com",
  /** 公开源码仓库（GPL-3.0）。 */
  sourceUrl: "https://github.com/xiaoHaoZ1/JiaRenXia",
  /** 守护家人侠公开源码仓库（GPL-3.0，2026-10-27 开源）。 */
  guardianSourceUrl: "https://github.com/xiaoHaoZ1/ShouHuXia",
  /** 用户群：QQ群号、加群链接（二维码卡片截图在 public/qq-group.jpg）与展示用图片。 */
  qqGroupNumber: "707799492",
  qqGroupUrl: "https://qm.qq.com/q/Z94pErlPmo",
  qqGroupQr: "/qq-group.jpg",
  /** 当前可下载的 Android 版本；留空表示尚未发布。 */
  apkVersion: "2.4.6",
  /** 与安装包一致的 versionCode；App 端「联网检查更新」按它判断新旧。 */
  apkVersionCode: 64,
  /** 本版更新说明（App 更新弹窗与下载页都可能展示；发布时与安装包同步更新）。 */
  apkNotes: "事项编辑页新增「标记已办」：从通知、插件或家事页打开已有且没办完的事项，改完直接标记完成，不用再回家事页打勾。打完电话会发一条通知，锁屏时也能直接点「联系上了」或「没联系上」，不用回到 App。新添加第一位家人后会问你要不要每周提醒联系；微信转发的文字消息会自动整理成待办，核对日期后点「保存到家事」即可，也能在「家事 → 更多 → 粘贴消息记家事」里粘贴文字。同时包含 2.4.5 新功能：桌面插件「家事时间线」顶部新增一张卡片：今天是你来到这世界的第几天，离下一个整千天还有多久（需在自己的资料里填好出生年月日，农历也可以）。同时包含 2.4.4 新功能：「孕期」记下预产期就能看孕几周几天和下次产检，孕 36 周提醒备齐待产包；宝宝出生后一步加进家谱、报喜，列出出生后要办的事，提醒满月和百天。「用药」记下每种药怎么吃、吃多久，疗程到期和长期药拿药会提醒，到点提醒按时吃药，看病时打开「给医生看」。打电话前提醒要问的事；「问一问」把情况整理成一段话发给医生或家人。「我的」页新增守护家人侠推荐。",
  /** APK 文件大小与 SHA-256（供下载页核对；发布时与安装包同步更新）。 */
  apkSizeBytes: 3_994_323,
  apkSha256: "a588e94ebab8e90fc82c931d5c63287c43167e3fa838e65deed76cecc9f88cf9",
  /** APK 下载地址：下载服务 dl.jiarenxia.com（Worker jrx-dl + R2 jrx-download），
   * 按版本命名；按 ?src=（web/update/legacy/direct）分日期计数到 D1。 */
  apkDownloadUrl: `${DOWNLOAD_BASE}/jiarenxia-2.4.6.apk`,
  /** 备用下载：同一个正式包上传到公开仓库 GitHub Release（tag v<版本>，文件名同 R2），
   * 国内部分线路比 dl 快。留空则下载页不显示备用链接；须与 apkVersion 一致，
   * 不一致时 prerender 直接让构建失败。 */
  apkGithubUrl: "https://github.com/xiaoHaoZ1/JiaRenXia/releases/download/v2.4.6/jiarenxia-2.4.6.apk",
};

/** 家人侠测试版：debug 构建（applicationId com.jiarenxia.app.debug、debug 签名，
 * 应用名「家人侠-测试版」），可与正式版同时安装、数据互不相通。
 * 发布测试版时：构建 :app:assembleDebug，把 app-debug.apk 按
 * 「jiarenxia-beta-<versionName 去掉 -debug>.apk」上传 R2 桶 jrx-download，
 * 并同步这里的版本/大小/校验值。version 留空表示暂无测试版。 */
export const APK_BETA = {
  /** 安装包的 versionName，含 -debug 后缀 */
  version: "2.4.6-debug",
  /** 与安装包一致的 versionCode；更新清单 channels.beta 用 */
  versionCode: 64,
  sizeBytes: 26_701_021,
  sha256: "ac219454c9a7adc698a3e4d3c0ff11a9937c1a4c36ba5c46c16812776c067988",
  file: `${DOWNLOAD_BASE}/jiarenxia-beta-2.4.6.apk`,
};

/** 家人侠演示版：demo 构建（applicationId com.jiarenxia.app.demo、debug 签名，
 * 应用名「家人侠-演示版」），预装明朝示例家谱，与正式版、测试版可同时安装。
 * 碰一碰使用独立 AID，只能与演示版互碰；「我的 → 重置演示数据」恢复初始数据。
 * 两个视角：朱棣（groom，朱家 35 位家人）与徐皇后（bride，徐家 8 位家人），
 * 两台手机各装一个即可演示「碰一碰结为夫妻」。version 留空表示暂无演示版。 */
export const APK_DEMO = {
  /** 安装包的 versionName，含 -demo 后缀 */
  version: "2.4.6-demo",
  /** 与安装包一致的 versionCode；更新清单 channels.demo 用 */
  versionCode: 64,
  groom: {
    label: "朱棣",
    sizeBytes: 26_099_521,
    sha256: "acdf174f6da096edbe0d1041217d49ae0c5c8befb7a8802bd3752c451ae0c1b3",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-zhudi-2.4.6.apk`,
  },
  bride: {
    label: "徐皇后",
    sizeBytes: 26_520_468,
    sha256: "fba75daebcea80fd8d3de9731637b16e953954386e68abc8df783cb92806ed42",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-xu-2.4.6.apk`,
  },
};

/** 守护家人侠单品页展示的应用信息。安装包放站点根目录、不入库；
 * 发新版时更新这里的版本/大小/校验值并替换安装包。version 留空表示尚未发布。 */
export const SHOUHUXIA = {
  id: "shouhuxia",
  name: "守护家人侠",
  icon: "shield",
  stage: "正式版",
  description:
    "装在长辈手机上：锁屏后太久没人用手机，先响铃请 TA 确认；没人应答就自动打给紧急联系人，" +
    "还能每天发一条平安短信。不联网、不注册，设置只存在这台手机里。",
  version: "1.2.0",
  /** 发布日期与本版亮点（展示在下载卡上） */
  released: "2026-11-11",
  whatsNew: "更名「守护家人侠」：应用名、短信前缀与界面文案更新；功能同 1.1.0（四步向导、1–3 位紧急联系人、报警先短信再依次拨号）。注意：升级后原演练记录失效，重新开启守护前需再做一次实机演练。",
  sizeBytes: 1_686_751,
  sha256: "ee757d83a52d5adc8be09c7346fc0a2bf7cae435115373a1cfa099ee0a8259b4",
  /** 安装包地址：下载服务按版本命名 */
  file: `${DOWNLOAD_BASE}/shouhuxia-1.2.0.apk`,
  minAndroid: "8.0",
  note: "首次使用请按首页向导完成权限设置和一次「实机演练」，确认能响铃、能发短信、能拨通后，守护即可开启。",
  en: {
    name: "FamilyGuardian",
    stage: "Stable",
    description:
      "Installed on an elder's phone: if the phone sits untouched too long after lock, it first " +
      "rings to ask them to confirm; with no answer it automatically calls emergency contacts — " +
      "and can send a daily check-in text. Offline, no sign-up, settings stay on the phone.",
    whatsNew: "Renamed to FamilyGuardian (守护家人侠): app name, SMS prefix and UI copy updated; same features as 1.1.0. Note: the drill record from older versions becomes invalid — run a new live drill before re-enabling the guard.",
    note: "On first use, finish the home wizard — permissions plus one live drill — to confirm it can ring, text and dial; the guard can then be enabled.",
  },
} as const;
