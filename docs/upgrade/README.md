# 家人侠产品定位升级与首页改版 · 设计评审稿

> 当前独立分支已接入本机守护。单应用使用、双仓构建、旧版切换及权限说明见 [本机守护实施记录](LOCAL_GUARDIAN.md)。下文保留初次评审背景。

日期：2026-12-21  
状态：设计评审已确认；第一阶段（家庭首页改版）已实施，实施记录见 [IMPLEMENTATION.md](IMPLEMENTATION.md)  
适用范围：家人侠 `2.7.0` / 守护家人侠 `1.2.0`

> 已确认决策：守护整合选方案 C（本阶段不动守护）；长期单仓、暂不并仓；家庭首页用方案 A；底部导航三栏 + 守护按需出现（守护未接入前维持三栏）；演练凭据绑定守护模块版本方向。
> 第一阶段仅修改家人侠首页，未修改守护家人侠、未并仓、未接入守护模块、未新增权限。

> 本目录是一次产品定位升级的完整评审材料，供确认方向后再进入实施。
> 交互原型（单文件、离线可开）：[`docs/design/upgrade-prototype.html`](../design/upgrade-prototype.html)

## 一句话结论

家人侠的下一步不是继续增加功能，而是把已有的家庭资料、日期、联系记录、用药、家事和守护能力，串成一个**「看见该关心谁 → 顺手做一件小事 → 记一笔 → 以后还能看见」的家庭关怀闭环**。

- 产品定位：从「家庭资料管理工具」升级为**有温度的家庭关怀工具**，长期围绕「了解家人、关心家人、守护家人」。
- 首页：保留家人名单为核心；顶部把「家庭关系图」和「共享与连接」做成等宽、等高、同层级的两个轻入口；新增按真实数据自动出现的「近期关怀」，默认最多 3 条、有内容才显示、每条都能直接行动；删除列表底部重复的共享入口。
- 守护整合：**推荐方案 C，但加三个前提**——① 独立精简版守护侠长期保留，作为长辈手机的首选；② 家人侠里的守护是「这台手机上的本机能力」，默认关闭、不伪装成远程看护；③ 两个 App 共用一套守护模块、一套设计系统、明确单实例互斥与迁移交接，长期建议收敛到一个代码仓库。
- 底部导航：首页方案默认推荐「四栏」作为评审基线；**长期建议采用「三栏 + 守护按需出现」**——默认不常驻一个大多数用户用不到的守护 Tab；本机开启守护后自动成为第四个 Tab，也允许在功能管理中隐藏。

## 文档导航

| 文档 | 对应交付内容 |
|---|---|
| [01-current-diagnosis.md](01-current-diagnosis.md) | 1. 当前家人侠产品体验完整诊断；用户持续使用的真正理由；定位升级原则 |
| [02-guardian-integration.md](02-guardian-integration.md) | 2. 守护侠拆分原因与今天是否成立；3. A/B/C 方案对比与明确推荐；8. 守护模块整合技术架构、双仓库共享代码方案与迁移方案 |
| [03-ia-and-screens.md](03-ia-and-screens.md) | 4. 新版完整信息架构；5. 家庭/家事/守护/我的四页设计；6. 两套家庭首页布局方案；设计规范与文案 |
| [04-roadmap-risk-acceptance.md](04-roadmap-risk-acceptance.md) | 9. 分阶段开发计划、风险清单、验收标准；待确认决策 |
| [IMPLEMENTATION.md](IMPLEMENTATION.md) | 第一阶段实施记录：关怀规则、改动文件、验证结果、截图索引 |
| [../design/upgrade-prototype.html](../design/upgrade-prototype.html) | 7. 可直接打开的高保真 HTML 交互原型（家书/经典、浅色/深色、大字号、多场景、四页与守护向导） |

## 调研依据

- 家人侠：`AGENTS.md`、`README.md`、`docs/VISION.md`、`BRAND.md`、`ARCHITECTURE.md`、`DEVELOPMENT_PLAN.md`（含 2.22 家书改版、6.5 守护迁移）、`FAMILY_AFFAIRS.md`（联系提醒、主动关怀、用药、长辈模式、守护推荐）、`docs/design/jiashu-*.html`、`docs/design/jiashu.css`，以及 `apps/android` 当前源码（`MainShell.kt`、`FamilyScreen.kt`、`FamilyViewModel.kt`、`FamilyHomeModel.kt`、`ReminderScreen.kt`、`CareSuggestion.kt`、`MedOnTime.kt`、`ElderHomeScreen.kt`、`MineScreen.kt`、`SettingsRepository.kt`、`AndroidManifest.xml` 等）。
- 守护家人侠：`AGENTS.md`、`README.md`、`docs/GUARDIAN_MODULE.md`、`docs/HANDOFF.md`、`docs/DEVICE_VERIFY_TODO.md`、`feature/guardian` 全部关键源码（`GuardEngine`、`GuardStore`、`Drill`、`Permissions`、`AlarmScheduler`、`GuardianHome`、`GuardianTab`）、`guardianapp` 源码与构建配置。
- 历史：家人侠公开仓库提交 `008d52c`（2.0.0 双应用）→ `8e62a36`（守护侠独立图标/主题）→ `49af77f`（2.1.0 守护侠源码移至独立工程）；`DEVELOPMENT_PLAN` 6.5 与 C3 相关记录；守护家人侠 1.0.0 → 1.2.0 提交记录。
- 实测体量：本机已构建产物家人侠 release 约 4.01 MB、守护家人侠 release 约 1.69 MB（debug 包因调试符号与未压缩差异很大，不作体积比较）。

## 给评审者的阅读顺序

1. 先打开交互原型，切换右上角「家书 / 经典」「浅色 / 深色」「字号」「场景」「方案 A / B」，感受四页与守护向导。
2. 读 `01-current-diagnosis.md`，确认问题定义是否同意。
3. 读 `02-guardian-integration.md`，确认是否接受方案 C 及其前提与迁移方式。
4. 读 `03-ia-and-screens.md`，在首页方案 A/B、底部导航形态上做取舍。
5. 读 `04-roadmap-risk-acceptance.md` 末尾的「待确认决策」，确认后按阶段进入实施。
