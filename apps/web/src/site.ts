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
  apkVersion: "2.6.0",
  /** 与安装包一致的 versionCode；App 端「联网检查更新」按它判断新旧。 */
  apkVersionCode: 67,
  /** 本版更新说明（App 更新弹窗与下载页都可能展示；发布时与安装包同步更新）。 */
  apkNotes: "家事页新增「主动关怀」，根据平时的联系间隔建议你联系家人，可在「更多」中关闭。人物详情新增「家人近况」，汇总最近 90 天的记录和未来 30 天的安排。在「家事 → 更多」打开月度回顾或年度回顾，查看联系趋势、见面天数、重要日子和已办家事。全部在本机整理，不读取系统通话记录。",
  /** APK 文件大小与 SHA-256（供下载页核对；发布时与安装包同步更新）。 */
  apkSizeBytes: 4095411,
  apkSha256: "406c81f7253695eab95910a331bea2af9829ba647db7bc1935eea8c83c8989a9",
  /** APK 下载地址：下载服务 dl.jiarenxia.com（Worker jrx-dl + R2 jrx-download），
   * 按版本命名；按 ?src=（web/update/legacy/direct）分日期计数到 D1。 */
  apkDownloadUrl: `${DOWNLOAD_BASE}/jiarenxia-2.6.0.apk`,
  /** 备用下载：同一个正式包上传到公开仓库 GitHub Release（tag v<版本>，文件名同 R2），
   * 国内部分线路比 dl 快。留空则下载页不显示备用链接；须与 apkVersion 一致，
   * 不一致时 prerender 直接让构建失败。 */
  apkGithubUrl: "https://github.com/xiaoHaoZ1/JiaRenXia/releases/download/v2.6.0/jiarenxia-2.6.0.apk",
};

/** 家人侠测试版：debug 构建（applicationId com.jiarenxia.app.debug、debug 签名，
 * 应用名「家人侠-测试版」），可与正式版同时安装、数据互不相通。
 * 发布测试版时：构建 :app:assembleDebug，把 app-debug.apk 按
 * 「jiarenxia-beta-<versionName 去掉 -debug>.apk」上传 R2 桶 jrx-download，
 * 并同步这里的版本/大小/校验值。version 留空表示暂无测试版。 */
export const APK_BETA = {
  /** 安装包的 versionName，含 -debug 后缀 */
  version: "2.6.0-debug",
  /** 与安装包一致的 versionCode；更新清单 channels.beta 用 */
  versionCode: 67,
  sizeBytes: 26643628,
  sha256: "12e560ac6f8c22bc1a246240f9e0a5501a32b9e200f16743968a867ba568581c",
  file: `${DOWNLOAD_BASE}/jiarenxia-beta-2.6.0.apk`,
};

/** 家人侠演示版：demo 构建（applicationId com.jiarenxia.app.demo、debug 签名，
 * 应用名「家人侠-演示版」），预装明朝示例家谱，与正式版、测试版可同时安装。
 * 碰一碰使用独立 AID，只能与演示版互碰；「我的 → 重置演示数据」恢复初始数据。
 * 两个视角：朱棣（groom，朱家 35 位家人）与徐皇后（bride，徐家 8 位家人），
 * 两台手机各装一个即可演示「碰一碰结为夫妻」。version 留空表示暂无演示版。 */
export const APK_DEMO = {
  /** 安装包的 versionName，含 -demo 后缀 */
  version: "2.6.0-demo",
  /** 与安装包一致的 versionCode；更新清单 channels.demo 用 */
  versionCode: 67,
  groom: {
    label: "朱棣",
    sizeBytes: 26430339,
    sha256: "4556acba9a6bcdf6658789bf4dac99731d172efd2e781a8960744859159a5ea0",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-zhudi-2.6.0.apk`,
  },
  bride: {
    label: "徐皇后",
    sizeBytes: 26854762,
    sha256: "584ac4f5104e53f3c2cfc57e598112785879a16982021545ff18345338db72b4",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-xu-2.6.0.apk`,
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
