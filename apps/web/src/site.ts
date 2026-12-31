// 站点常量：本站为纯静态页面，部署在 Cloudflare Pages。发新版 APK 时更新
// 这里的版本，并把安装包按「名字-版本.apk」上传到 R2 桶 jrx-download
//（wrangler r2 object put，见 docs/deployment/LOCAL_WINDOWS.md）；
// 正式包还要用 gh release create v<版本> 传到 GitHub Release 并更新 apkGithubUrl。

export const DOWNLOAD_BASE = "https://dl.jiarenxia.com";

export const SITE = {
  contactEmail: "2107290326@qq.com",
  /** 公开源码仓库（GPL-3.0）。 */
  sourceUrl: "https://github.com/xiaoHaoZ1/JiaRenXia",
  /** 用户群：QQ群号、加群链接（二维码卡片截图在 public/qq-group.jpg）与展示用图片。 */
  qqGroupNumber: "707799492",
  qqGroupUrl: "https://qm.qq.com/q/Z94pErlPmo",
  qqGroupQr: "/qq-group.jpg",
  /** 当前可下载的 Android 版本；留空表示尚未发布。 */
  apkVersion: "2.10.1",
  /** 与安装包一致的 versionCode；App 端「联网检查更新」按它判断新旧。 */
  apkVersionCode: 75,
  /** 本版更新说明（App 更新弹窗与下载页都可能展示；发布时与安装包同步更新）。 */
  apkNotes: "家庭首页移除重复的关系图和共享入口，家人名单恢复头像与至亲两列卡片，姓名旁显示称谓和最近生日资料。家书主题顶部改用可点击的封面卡片，点击图片即可更换全家福背景或恢复默认；分组标题改为清爽字标，「兄弟姐妹的家庭」并入「兄弟姐妹」，「子女的家庭」改为「子女及晚辈」。",
  /** APK 文件大小与 SHA-256（供下载页核对；发布时与安装包同步更新）。 */
  apkSizeBytes: 4567351,
  apkSha256: "967f6077bb0ea94b3650f70c49bd9f5542aa140822a509db21ff43ee0be7636a",
  /** APK 下载地址：下载服务 dl.jiarenxia.com（Worker jrx-dl + R2 jrx-download），
   * 按版本命名；按 ?src=（web/update/legacy/direct）分日期计数到 D1。 */
  apkDownloadUrl: `${DOWNLOAD_BASE}/jiarenxia-2.10.1.apk`,
  /** 备用下载：同一个正式包上传到公开仓库 GitHub Release（tag v<版本>，文件名同 R2），
   * 国内部分线路比 dl 快。留空则下载页不显示备用链接；须与 apkVersion 一致，
   * 不一致时 prerender 直接让构建失败。 */
  apkGithubUrl: "https://github.com/xiaoHaoZ1/JiaRenXia/releases/download/v2.10.1/jiarenxia-2.10.1.apk",
};

/** 家人侠测试版：debug 构建（applicationId com.jiarenxia.app.debug、debug 签名，
 * 应用名「家人侠-测试版」），可与正式版同时安装、数据互不相通。
 * 发布测试版时：构建 :app:assembleDebug，把 app-debug.apk 按
 * 「jiarenxia-beta-<versionName 去掉 -debug>.apk」上传 R2 桶 jrx-download，
 * 并同步这里的版本/大小/校验值。version 留空表示暂无测试版。 */
export const APK_BETA = {
  /** 安装包的 versionName，含 -debug 后缀 */
  version: "2.7.1-debug",
  /** 与安装包一致的 versionCode；更新清单 channels.beta 用 */
  versionCode: 69,
  sizeBytes: 27099524,
  sha256: "700878ffa43301d2fd09f6ab55f8214fc96645f7bbbaea1c83ac2aef145ca646",
  file: `${DOWNLOAD_BASE}/jiarenxia-beta-2.7.1.apk`,
};

/** 家人侠演示版：demo 构建（applicationId com.jiarenxia.app.demo、debug 签名，
 * 应用名「家人侠-演示版」），预装明朝示例家谱，与正式版、测试版可同时安装。
 * 碰一碰使用独立 AID，只能与演示版互碰；「我的 → 重置演示数据」恢复初始数据。
 * 两个视角：朱棣（groom，朱家 35 位家人）与徐皇后（bride，徐家 8 位家人），
 * 两台手机各装一个即可演示「碰一碰结为夫妻」。version 留空表示暂无演示版。 */
export const APK_DEMO = {
  /** 安装包的 versionName，含 -demo 后缀 */
  version: "2.7.1-demo",
  /** 与安装包一致的 versionCode；更新清单 channels.demo 用 */
  versionCode: 69,
  groom: {
    label: "朱棣",
    sizeBytes: 26872743,
    sha256: "8626e8811028449df13f70c06c2c225825f62bc70f6938808c03947cc66e05b4",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-zhudi-2.7.1.apk`,
  },
  bride: {
    label: "徐皇后",
    sizeBytes: 27302388,
    sha256: "d740ae2be8b2250842d07af3117644dd74ff87bc90f38bd160bd397a648e4c52",
    file: `${DOWNLOAD_BASE}/jiarenxia-demo-xu-2.7.1.apk`,
  },
};

