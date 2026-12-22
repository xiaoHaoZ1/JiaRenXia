# 第一阶段实施记录 · 家庭首页改版

日期：2026-12-21  
分支：`feature/product-upgrade-design`  
范围：仅家人侠 Android 首页改版；未修改守护家人侠、未并仓、未接入守护模块、未新增权限与联网行为。

## 1. 已确认并落地的产品决策

- 守护整合方案 C、单仓目标、演练凭据绑定守护模块版本：记录于设计文档，本阶段未实施守护侧代码。
- 家庭首页采用方案 A「关怀清单」。
- 底部导航维持现状（三栏：家庭 / 家事 / 我的），本阶段不新增守护 Tab。
- 顶部「家庭关系图 / 共享与连接」并排等宽等高、线性图标 + 文字、无副标题；列表底部重复的「共享与连接」已删除。
- 「今日惦记」升级为「近期关怀」，不再保留重复区域；经典风格原有的今日生日横幅与近期生日卡一并移除，统一使用「近期关怀」。

## 2. 实现要点

### 2.1 关怀聚合（domain 纯逻辑）

新增 `apps/android/app/src/main/java/io/github/xiaohaoz1/jiarenxia/domain/HomeCareDigest.kt`：

- 输入 `HomeCareSource`：完整家庭视图、当前时刻/时区、农历、默认号码、重要日期、联系计划/记录、事项、用药与按时吃设置、回家计划、主动关怀偏好、用药提醒开关。不直接访问数据库或 Android API。
- 输出 `List<HomeCareItem>`（最多 6 条，界面默认展示前 3 条）：条目含类型、优先级、主体人物、标题、强调片段与语义色、副标题、动作类型/目标、行点击动作/目标。
- 优先级：生日/纪念日 0–3 天内（1）→ 联系计划到期 / 主动关怀（2）→ 今日下一个按时吃药时刻（3）→ 逾期或 7 天内事项（4）→ 生日/纪念日 4–7 天（5）→ 回家看看到期（6）。
- 内容来源与口径：
  - 生日：在世家人（含本人），未来 0–7 天；农历显示农历原文；有默认号码且非本人时动作为「打个电话」，否则「查看」。
  - 纪念日：结婚/领证/恋爱（夫妻共享），未来 0–7 天；不展示忌日与上坟（留在家事）。
  - 联系到期：已设周期且到期，排除「不提醒」；从未联系与超期均有专门文案。
  - 主动关怀：复用 `suggestCare`（受全局开关、已设周期互斥、不提醒、逐人暂缓约束）。
  - 用药仅显示本人今天的下一班，保留到该分钟结束，再单独刷新关怀清单。副标题仅列药品种数，点「查看」进入本人详情。仅有本人时仍可展示关怀。家人用药档案和照片规则见《家庭事务》第 23 节。
  - 事项：未办、未归档、7 天内（含任意逾期）；「去办」进入现有事项编辑页。
  - 回家看看：复用 `HomeVisitSchedule.homes` 的到期家；全部成员「不提醒」时跳过；动作为「记一次」回家。
- 去重与密度：
  - 同 id 去重；每人最多 2 条，其中关系类（生日/纪念日/联系/关怀/回家）每人最多 1 条。
  - 事项最多 2 条、回家看看最多 1 条，避免首页变成第二个家事页。
  - 最多 6 条；界面默认 3 条，「展开另外 N 项」展开到 6 条；标题「全部家事 ›」进入家事 Tab。
- 跨日/过期数据：`today`、当前分钟均来自注入的 `nowMillis + zoneId`；`FamilyViewModel` 复用 `AndroidContactStatsClock` 的跨天、系统时间/时区变化与回前台刷新信号触发重算。
- 无内容时返回空列表，界面整块隐藏（含分隔线），无占位。

### 2.2 FamilyViewModel 与数据复用

- 新增注入 `FamilyTaskRepository`、`MedicationRepository`、`HomeVisitRepository`、`ContactStatsClock`。
- 共享核心流 `coreDataFlow`（`shareIn`，单订阅）：`observeOverview`、默认号码、联系计划、联系记录只查询/订阅一次；base 与 care 两条流共用，避免重复查库与重复推导称谓。
- 生日使用 `FamilyOverview` 自带生日，不额外查询；日期、事项、用药/偏好、回家计划、主动关怀偏好、用药开关分别只订阅一次。
- `FamilyViewModel.ui` 通过共享核心流与 `careFlow` 组合；不新增 Room 表、不改备份/共享/提醒格式。
- 新增 `logContact`、`logHomeVisit` 与一次性 `message` 流：保存成功后由现有 Room 流自动驱动界面刷新（条目消失/更新），并用 Toast 反馈。
- 任务由现有 `onOpenTaskEdit` 进入编辑/标记已办，返回后自动刷新。

### 2.3 UI

- `FamilyScreen.kt` 重写家庭首页结构，保留原有家人名单组件与能力：
  - `HomeQuickLinks`：家书为发丝线分栏行（48dp min 高、平分宽度、中间 1dp 分隔、线性图标 + 文字）；经典为两个等宽描边按钮。
  - `HomeCareSection`：家书为无卡片行式列表（发丝线分隔），经典为 `JrxCard` 卡片；标题 +「全部家事 ›」+ 最多 3/6 条 + 展开/收起。
  - 关怀行支持强调片段着色（朱砂/墨青/藤黄）、右侧动作（`TextButton`）、整行左侧点击区域；动作映射拨号、联系编辑面板、人物详情、事项编辑、回家记一次。
  - 联系「记一次」复用 `ContactLogEditorDialog`（统一联系记录面板）。
  - 经典页头改为标题 + 摘要 + 右上「查找 / 添加」文字动作；经典分组标题「核心家人」统一为「至亲」（与家书信息架构一致）。
  - 家人名单仍为 LazyColumn 懒加载逐人行（家书/经典均保持懒加载），保留常用家人、至亲、其他家人折叠、故去家人、长按置顶、管理入口、大字体适配。
  - 新用户（仅自己）隐藏双入口与近期关怀，仅显示空状态与添加家人。
- `MainShell.kt`：新增 `onOpenTask`（跳事项编辑）、`onOpenAffairs`（切换到家事 Tab）回调；底部三栏不变。
- 未新增权限、未引入联网、未改数据库版本。

### 2.4 测试与截图

- 新增 `HomeCareDigestTest`：13 个用例覆盖优先级、文案/强调段、每人上限与关系类去重、不提醒/暂缓、主动关怀开关、按时吃开关与下一班次、事项窗口/上限/已办归档、回家看看、最多 6 条、跨日与农历、空家庭、已故排除、从未联系。
- 新增/更新 `FamilyHomeInteractionTest`：双入口等宽等高与唯一性、经典双入口、关怀 3→5 展开、各类动作回调、空关怀隐藏、联系面板保存、回家记一次、500 人滚动。
- 更新 `FamilyHomeShotsTest` 与 `ScreenShotsTest` 断言；新增关怀的浅色/深色/经典/经典深色/大字号/空/大家庭/长姓名截图，以及展开态截图。
- 全部测试使用合成家庭数据，未使用真机真实家庭资料。

### 2.5 回归与验证结果

执行命令（`apps/android` 下）：

```text
gradlew.bat :app:testDebugUnitTest :core:kinship:test :core:model:test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

结果：

- `:app:testDebugUnitTest`：1713 tests，0 failures，27 skipped；`:core:kinship:test`、`:core:model:test` 通过。
- `:app:lintDebug`：通过，0 error（仅既有 warning）。
- `:app:assembleDebug`：成功，`app-debug.apk` 27,059,914 字节。
- 首页改版阶段的带签名包为 4,193,715 字节，比官网 2.7.0 的 4,177,331 字节增加 16 KiB。此前对比用的 4,010,707 字节文件属于旧版 2.4.6。
- 原有备份、恢复、共享、提醒、联系、用药、家庭日历、人物详情等测试与构建均未回归失败。

## 3. 截图索引（`docs/upgrade/screenshots/`）

| 文件 | 场景 |
|---|---|
| `before_jiashu.png` / `after_jiashu.png` | 改版前 / 后 · 家书浅色（同一 Demo 合成家庭，含近期关怀） |
| `before_classic.png` / `after_classic.png` | 改版前 / 后 · 经典浅色 |
| `after_small_family_jiashu.png` | 5 人小家庭 · 家书 · 近期关怀默认 3 条 |
| `after_classic_care.png` | 5 人小家庭 · 经典 · 近期关怀卡片 |
| `after_jiashu_dark.png` / `after_classic_dark.png` | 深色模式（家书 / 经典） |
| `after_large_font.png` | 系统 160% + 应用 130% 特大字号 |
| `after_care_expanded.png` | 近期关怀展开 5 条（覆盖事项/纪念日） |
| `after_care_empty.png` | 无近期关怀自动隐藏 |
| `after_large_family.png` | 55 人大家庭（至亲预览 + 折叠分组 + 近期关怀） |
| `after_long_names.png` | 长姓名/长称谓 |
| `after_new_user.png` | 新用户空状态（仅本人） |

## 4. 修改文件与提交

- 修改：
  - `apps/android/app/src/main/java/io/github/xiaohaoz1/jiarenxia/ui/family/FamilyScreen.kt`
  - `apps/android/app/src/main/java/io/github/xiaohaoz1/jiarenxia/ui/family/FamilyViewModel.kt`
  - `apps/android/app/src/main/java/io/github/xiaohaoz1/jiarenxia/ui/main/MainShell.kt`
  - 测试文件：`ScreenShotsTest.kt`、`FamilyHomeShotsTest.kt`、`FamilyHomeInteractionTest.kt`、`Demo.kt`、`FamilyHomeFixtures.kt`
- 新增：
  - `apps/android/app/src/main/java/io/github/xiaohaoz1/jiarenxia/domain/HomeCareDigest.kt`
  - `apps/android/app/src/test/java/io/github/xiaohaoz1/jiarenxia/domain/HomeCareDigestTest.kt`
  - `docs/upgrade/IMPLEMENTATION.md`、`docs/upgrade/screenshots/*`
- 设计文档同步：`docs/upgrade/03-ia-and-screens.md`、`docs/upgrade/README.md`、`docs/DEVELOPMENT_PLAN.md`（2.24 节）。
- 本阶段未修改守护家人侠仓库，未并仓；提交仅在独立分支，未合并 main。

## 5. 第一阶段结束时的待办

守护接入及验证范围现见 [本机守护实施记录](LOCAL_GUARDIAN.md)。

- 守护模块接入、守护 Tab、交接桥接、演练凭据模块版本改造：留待第二阶段。
- 首页守护异常条目：未模拟、未加入占位（按要求本阶段不展示模拟守护数据）。
- 真机实机走查与全尺寸设备截图：已在 Robolectric 412dp 多场景与大字号下验证；真机安装走查可在合并前补做。
- 官网/README 正式截图如需要更新，需单独执行 opt-in 截图任务（本阶段未覆盖真实官网素材）。
