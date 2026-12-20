# 通过 Android 系统通话记录同步家人联系记录 — 可行性调查

调查日期：2026-12-20  
调查对象：家人侠 2.4.7（`apps/android`，`minSdk 26 / targetSdk 36 / compileSdk 36`）  
结论先行：**不建议把 `READ_CALL_LOG` 能力合入正式版主包**。正式版继续使用现有「手动记联系 + 打完电话记一笔（PostCallNotifier）」即可；系统通话记录同步仅作为独立原型变体（`calllogPrototype`，独立 applicationId、单独清单权限）保留研究，不发布、不合并 main。

---

## 一、`READ_CALL_LOG` 的权限限制与授权条件

### 1. Android 权限定义（API 26 → 当前）

- Android 官方 `Manifest.permission` 当前参考文档明确：
  - `READ_CALL_LOG` 的保护级别为 `dangerous`；
  - 同时被标注为 **hard restricted permission（硬受限权限）**：“cannot be held by an app until the installer on record allowlists the permission”，即安装器（安装来源）必须在安装时将其加入允许列表，应用才可能持有该权限。
  - 来源：<https://developer.android.com/reference/android/Manifest.permission#READ_CALL_LOG>（2026-12-20 访问；页面当前对应 API 37）。
- AOSP 源码版本差异（已直接核对 `frameworks/base/core/res/AndroidManifest.xml` 标签）：
  - `android-9.0.0_r1`（Android 9 / API 28）：`READ_CALL_LOG` 仅为 `protectionLevel="dangerous"`，没有 `hardRestricted` 标志。
  - `android-10.0.0_r1`（Android 10 / API 29）起：新增 `android:permissionFlags="hardRestricted"`。
  - `android-14.0.0_r1`、`android-15.0.0_r1`、`android-16.0.0_r1`、`android-17.0.0_r1`：仍为 `protectionLevel="dangerous"` + `permissionFlags="hardRestricted"`。
  - 来源：
    - <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-9.0.0_r1/core/res/AndroidManifest.xml>
    - <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-10.0.0_r1/core/res/AndroidManifest.xml>
    - <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-14.0.0_r1/core/res/AndroidManifest.xml>
    - <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/res/AndroidManifest.xml>
- `PackageInstaller.SessionParams#setWhitelistedRestrictedPermissions` 文档说明：
  - “Allowlisting is not granting the permissions, rather it allows the app to hold permissions which are otherwise restricted.”
  - 硬受限权限未经安装器允许列表时，应用不能持有；安装器可通过 `PackageInstaller`/PackageManager 相关接口改变允许列表；文档同时说明初始状态下受限权限可被允许，但最终由安装器与系统策略决定。
  - 来源：<https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setWhitelistedRestrictedPermissions(java.util.Set%3Cjava.lang.String%3E)>

**实际含义：**

| Android 版本 | `READ_CALL_LOG` 系统状态 | 普通非默认拨号应用能否稳定拿到 |
|---|---|---|
| Android 8.0–8.1（API 26–27） | `dangerous` 运行时权限 | 可申请，用户弹窗授权后可读 `CallLog` |
| Android 9（API 28） | `dangerous` 运行时权限 | 同上（仍受应用商店政策约束） |
| Android 10–17（API 29–37，本案目标 36） | `dangerous` + `hardRestricted` | **不能假定可用**；取决于安装器（应用商店/系统安装器/ADB）是否允许列表；用户仅点击“允许”也不一定能绕过安装器限制 |

### 2. 读取 CallLog 的 API 条件

- `CallLog.Calls` 文档：读取通话记录需要 `READ_CALL_LOG`（写入还需要 `WRITE_CALL_LOG`）；`Calls.CONTENT_URI` 等字段来自系统通话记录提供方。
- 来源：<https://developer.android.com/reference/android/provider/CallLog.Calls>
- 读取本功能只需要 `READ_CALL_LOG`，**不需要** `WRITE_CALL_LOG`、`READ_PHONE_STATE`、`READ_CONTACTS`、短信或通讯录权限；原型清单也只声明了 `READ_CALL_LOG` 一项新增权限。
- `CallLog.Calls` 的 `_ID / NUMBER / DATE / DURATION / TYPE` 自 API 1/16 起可用，API 26–36 字段本身兼容；但 `DATE/DURATION/TYPE` 的具体内容依赖系统拨号器与设备厂商，VoIP 通话在不同版本可能不在传统 `CONTENT_URI` 中（API 37 才有 `CONTENT_URI_WITH_VOIP_CALLS` 等新增 Uri），因此不能把“系统通话记录”当成完整通话历史。

---

## 二、Android 8 到当前版本的兼容情况

- Android 8.0（API 26）起有后台执行限制与隐式广播限制：
  - 后台服务受限；清单注册的隐式广播受限，只有部分豁免广播（如 `ACTION_BOOT_COMPLETED`、`ACTION_PHONE_STATE_CHANGED`、`ACTION_NEW_OUTGOING_CALL` 等）仍可接收。
  - 来源：<https://developer.android.com/about/versions/oreo/background>、<https://developer.android.com/guide/components/broadcast-exceptions>
  - 但 `PHONE_STATE` / `NEW_OUTGOING_CALL` 并不能提供可靠的历史记录、接通时长或全量通话；`PROCESS_OUTGOING_CALLS` 同样属于受限权限组且 API 29 起已弃用，不是可行的替代方案。
- Android 10（API 29）起 `READ_CALL_LOG` 变为 `hardRestricted`（见上）。
- Android 13（API 33）起通知需要 `POST_NOTIFICATIONS`；原型的自动同步不依赖发通知，不新增通知权限。
- Android 14/15/16/17 行为变更未放宽通话记录权限；AOSP 至 API 37 仍为 `hardRestricted`。
- `WorkManager` 周期任务：
  - 最小周期间隔 15 分钟，实际执行时间取决于系统约束与系统优化，**不保证准点**；
  - Doze/App Standby 会把 Job/Sync/闹钟推迟到维护窗口；
  - 来源：<https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work>、<https://developer.android.com/training/monitoring-device-state/doze-standby>
- 家人侠当前基线 `minSdk 26 / targetSdk 36 / compileSdk 36`，原型覆盖 Android 8.0–16 目标行为；Android 17（API 37）只是官方文档/AOSP 核对对象，未改 targetSdk。

**兼容性结论：** API 层面可以写出从 Android 8 到当前版本都能编译运行的读取/匹配代码；但**运行期可用性在 Android 10+ 由安装器允许列表决定，后台自动同步在 Doze/省电模式下只能尽力而为**。功能必须把“权限缺失/被拒绝/被撤回”作为正常状态处理，并保留手动记录路径。

---

## 三、小米、vivo、OPPO 等国内设备与商店限制

### 1. 金标联盟（ITGSA）统一权限标准（OPPO、vivo、小米、荣耀）

- 小米澎湃OS 开发者平台《权限使用及申请标准》（更新时间 2026-12-01）明确：该标准由金标联盟（ITGSA）成员厂商 **OPPO、vivo、小米、荣耀** 共同制定，要求最小必要、动态申请、用户知情同意、可撤销；不得申请与核心功能无关的权限；用户拒绝后不得强制退出，48 小时内不得反复索权；违规将面临权限降效、权限禁用等处置。
  - 来源：<https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2156>
- 小米《通话记录权限使用及申请标准》（更新时间 2026-05-26）：
  - 明确 `READ_CALL_LOG`/`WRITE_CALL_LOG` 为 dangerous 运行时权限，需按场景说明并提交截图/视频；
  - 要求运行时权限在用户与功能互动时再请求；仅申请所需权限（只读不要声明写）；拒绝/撤回权限不得强制退出或影响无关功能；48 小时内不得重复弹窗超过 1 次；
  - 列出了“可申请场景”，其中包含：
    - 数据备份及同步（本地备份/换机同步通话记录等）；
    - 归档通话数据（记录同对象的历史通话记录、通话时间/时长/内容等）；
    - 通话记录标记、来电信息、状态识别等；
  - 同时设置“例外功能/场景”评估与“无效功能/场景”（与核心用途无直接关系、出售/分享给第三方、无需权限也能实现目标任务等会被驳回/限制）；
  - 执行时间：2025-11-06 公示，**2026-02-06 起新上架应用**需全面符合，**2026-05-06 起存量应用更新**需符合；逾期/不合规会被权限降效或禁用。
  - 来源：<https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2079>
- 对家人侠而言：
  - “把系统通话记录中与家人号码匹配的已接通的呼入/呼出，归档为家人联系记录”在字面上接近“归档通话数据/数据备份及同步”，**可以按该场景准备说明材料**；
  - 但家人侠的核心用途是家庭档案与联系提醒，不是拨号器/通话备份工具，审核方仍可能认定并非核心必要功能，或要求走“例外场景”人工评估；**无法保证一定能过审**，且过审后仍可能因权限使用范围/频率被周期检测降效或禁用；
  - 原型已按标准做到：默认关闭、开启前用途说明、互动时请求权限、拒绝后回到手动记录、只读权限（不声明 `WRITE_CALL_LOG`）、不读取短信/通讯录、仅本机处理、不用于广告/分析/出售。
- vivo / OPPO：vivo、OPPO 为该 ITGSA 标准共同成员，适用同一套权限合规标准；OPPO 开放平台开发者协议也要求对拨打电话、通话记录等敏感接口向用户明显提示并取得主动同意，且不得调用与服务无关的终端能力。
  - OPPO 协议来源：<https://open.oppomobile.com/wiki/doc#id=10441>
  - vivo/OPPO 各自平台的具体审核入口与页面为动态文档，本次未能取得可稳定引用的独立公开链接；以 ITGSA 联合标准（小米官方页面明确列出四家成员）作为共同依据，实际送审前还应在各平台控制台确认最新规则。

### 2. 国内设备 ROM 的系统限制

- 小米 HyperOS、vivo OriginOS、OPPO ColorOS 等均有各自的省电/后台管理策略，可能延迟或中止周期性 Job/Worker；部分机型需用户手动允许自启动/后台运行。系统没有向普通应用承诺“通话结束立即收到广播/立刻同步”的能力。
- 原型因此不使用前台服务、精确闹钟或常驻进程，只用 WorkManager 周期任务（约 6 小时，允许系统延迟）加用户主动“立即同步”，并在界面明确“不保证实时”。真实机型上的延迟程度需在隔离测试机/模拟器上单独验证，不能假定。

---

## 四、主要应用商店审核影响

| 商店/生态 | 官方政策要点 | 对家人侠的影响 |
|---|---|---|
| Google Play | 《Permissions and APIs that Access Sensitive Information》：Call Log 权限组（`READ_CALL_LOG`、`WRITE_CALL_LOG`、`PROCESS_OUTGOING_CALLS` 等）要求应用**必须作为默认电话或 Assistant 处理程序注册**；不具备默认处理能力的应用**不得在清单声明**这些权限（连占位文本也不行）；还必须尊重用户拒绝并提供替代方案（政策明确举例：拒绝通话记录权限时允许用户手动输入号码）。来源：<https://support.google.com/googleplay/android-developer/answer/9888170?hl=en> | **家人侠不是默认拨号器/Assistant，不能在 Google Play 版本声明 `READ_CALL_LOG`**；只能保留手动/通知确认方案，原型不得上架 Google Play |
| 小米应用商店 | 按 ITGSA《通话记录权限使用及申请标准》审核/抽检，支持“归档通话数据/备份同步”或例外评估；不合规可权限降效/禁用；要求运行时申请、用途说明、拒绝可用、不能频繁索权 | 存在过审可能，但需提交功能截图/视频、说明场景与核心必要性，且不是默认拨号器；属于**中高风险**。即使通过，后续也需持续合规，且权限仍受 `hardRestricted` 安装器允许列表约束 |
| OPPO / vivo / 荣耀（ITGSA） | 同属金标联盟统一标准，四家互认整改结果；要求核心必要、动态申请、拒绝降级、不滥用 | 与小米类似，需逐平台权限合规审核；无法保证上架或长期保留权限；换机/省电管理需实测 |
| 其他国内商店（华为、腾讯应用宝等） | 通常对通话记录/短信等敏感权限从严审核；本次未逐家取得官方公开条款 | 不能假定可过审；若考虑独立增强版，需逐店预审 |

**审核影响结论：**

- Google Play：**直接不具备声明资格**（非默认电话/Assistant），没有讨论空间。
- 国内商店：不是“绝对不能申请”，但需要把功能定位为通话归档/备份同步或申请例外评估，且家人侠不是拨号器，审核存在实质不确定性；取得权限后仍受 Android 10+ `hardRestricted` 安装器允许列表与厂商权限降效政策约束。
- 因此，**正式版主包不应新增该权限**；即使要做独立增强版，也应单独上架/单独签名/单独接受审核，并在未获批准时保持手动记录能力。

---

## 五、普通非默认拨号应用能否稳定实现

**结论：不能稳定实现“自动、完整、实时”的系统通话记录同步。**

原因叠加：

1. **权限层**：Android 10+ `READ_CALL_LOG` 为 `hardRestricted`，必须安装器允许列表；Google Play 禁止非默认处理器声明；国内商店审核与权限降效存在不确定性。普通非默认拨号应用无法保证在任意设备上持有权限。
2. **行为层**：Android 8+ 后台限制与 Doze/App Standby 会推迟周期任务；没有可靠的通话结束回调给普通应用；WorkManager 最短 15 分钟且不保证准点；厂商省电策略进一步增加延迟/中止。
3. **数据层**：`CallLog` 不一定包含所有 VoIP 通话；通话时间、时长、类型由系统拨号器写入，与 App 内拨号时刻可能存在数秒差异，必须做窗口去重而非精确相等。
4. **审核层**：敏感权限审查与商店政策随时可能变化（ITGSA 标准 2026 年起分批强制），不是纯技术问题。

可以稳定做到的是：**用户主动开启、明确授权后手动触发一次同步，先预览再由用户确认写入；权限缺失/拒绝/撤回时无缝退回现有手动记录**。自动同步只能作为“开启且已首次确认后的尽力而为附加能力”，并明确不承诺实时。

---

## 六、是否适合正式版、独立增强版或仅保留手动同步

| 方案 | 判断 |
|---|---|
| **正式版主包直接加入 `READ_CALL_LOG`** | **不建议/不可行**。Google Play 直接违规；国内商店过审不确定；Android 10+ hardRestricted 导致功能在部分安装渠道不可用；与当前“默认不联网、最小权限、隐私优先”的产品定位冲突 |
| **独立增强版（单独 applicationId/签名/上架/下载页）** | **仅在以下前提成立时可考虑**：完成目标商店（至少小米/OPPO/vivo/荣耀）权限合规预审并取得明确通过；接受权限可能被安装器限制/后续降效；补做真机兼容与省电延迟实测；提供独立隐私说明（说明读取通话记录用于本机归档与预览确认）且保持默认关闭、首次预览确认、不联网。否则不建议投入发布 |
| **独立原型/研究分支（本次实现）** | **适合保留**。用于验证数据模型、预览确认、去重/删除/备份兼容与商店审核材料；以 `calllogPrototype` 隔离变体存在，不影响正式/测试/演示包权限 |
| **仅保留手动同步 + 打完电话提示** | **当前最稳妥的正式版方案**。现有「手动记联系」+「PostCallNotifier 打完电话通知确认」不需要任何通话记录权限，且可离线、稳定、合规 |

**明确建议：**

1. 本次原型**不合入 main、不修改正式版本号、不发布安装包**。
2. 正式版 2.4.7 及后续主版本**不增加 `READ_CALL_LOG`**，继续使用手动记录与打完电话通知确认。
3. 若业务确需系统通话记录同步，应走“独立增强版/独立产品”路线，先完成商店预审与真机验证，再决定是否发布；在未取得商店明确许可前，不要把权限代码或权限声明带进正式包。

---

## 七、不申请 `READ_CALL_LOG` 的替代方案

| 方案 | 能力/限制 | 结论 |
|---|---|---|
| 手动记联系（现有） | 用户在人物详情页记录电话/见面/消息；无权限、稳定、可补记 | **正式版主方案** |
| 打完电话记一笔（现有 `PostCallNotifier` / `PostCallReceiver`） | App 内发起拨号后，由通知动作或回到 App 的「联系上了吗」弹窗记一条；不读取系统通话记录，不需要通话记录权限；缺点是不感知“挂断”，需要用户确认 | **保留并继续作为正式版增强** |
| 系统 `ACTION_NEW_OUTGOING_CALL` / `PHONE_STATE` 广播 | 需要 `PROCESS_OUTGOING_CALLS` / `READ_PHONE_STATE` 等权限（`PROCESS_OUTGOING_CALLS` 属受限/已弃用）；不能可靠获得接通时长、历史记录，后台/厂商限制多 | 不可靠，不采用 |
| 默认拨号器角色（`ROLE_DIALER`）+ `InCallService`/`CallScreeningService` | 必须成为系统默认拨号器/通话服务，权限和审核门槛高，会改变用户默认电话应用；只为记录联系记录不值得 | 不适合家人侠 |
| 监听通知（NotificationListenerService）解析通话通知 | 需要通知使用权，读取通知内容违反隐私定位；通知样式厂商/版本差异大，易漏/误；商店审核风险高 | 不采用 |
| 无障碍服务/录屏/OCR/录音 | 违反用户约定与商店政策，侵入性高，耗电/不稳定 | **禁止** |
| 读取短信/微信聊天记录 | 与通话无关，权限更敏感，违反最小必要 | **禁止** |
| 系统通话记录选择器 | Android 没有官方返回选中通话记录的公开 picker；`ACTION_VIEW/ACTION_DIAL` 只打开界面不返回数据 | 不存在可用官方替代 |

---

## 八、官方来源清单（2026-12-20 访问）

Android 官方：

1. Manifest.permission（`READ_CALL_LOG` 危险 + hard restricted 说明）  
   <https://developer.android.com/reference/android/Manifest.permission#READ_CALL_LOG>
2. PackageInstaller.SessionParams#setWhitelistedRestrictedPermissions  
   <https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setWhitelistedRestrictedPermissions(java.util.Set%3Cjava.lang.String%3E)>
3. CallLog.Calls  
   <https://developer.android.com/reference/android/provider/CallLog.Calls>
4. AOSP AndroidManifest（Android 9/10/14/15/16/17）  
   <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-9.0.0_r1/core/res/AndroidManifest.xml>  
   <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-10.0.0_r1/core/res/AndroidManifest.xml>  
   <https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/res/AndroidManifest.xml>
5. 后台执行限制与隐式广播例外  
   <https://developer.android.com/about/versions/oreo/background>  
   <https://developer.android.com/guide/components/broadcast-exceptions>
6. WorkManager 周期任务与 Doze/App Standby  
   <https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work>  
   <https://developer.android.com/training/monitoring-device-state/doze-standby>

商店与厂商官方：

7. Google Play《Permissions and APIs that Access Sensitive Information》  
   <https://support.google.com/googleplay/android-developer/answer/9888170?hl=en>
8. 小米澎湃OS《通话记录权限使用及申请标准》  
   <https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2079>
9. 小米澎湃OS《权限使用及申请标准》（ITGSA 四厂商联合标准）  
   <https://dev.mi.com/xiaomihyperos/documentation/detail?pId=2156>
10. OPPO 开放平台开发者协议（敏感接口提示与主动同意条款）  
    <https://open.oppomobile.com/wiki/doc#id=10441>

> 说明：以上为公开官方文档/AOSP 源码核对结果；未在连接的真实手机上读取真实通话记录。不同厂商 ROM 的具体权限弹窗、省电策略与商店最新细则仍应在上架前以开发者后台最新版本复核。
