# 通话记录同步独立原型 — 设计、隔离与验证

基线：家人侠 2.4.7（`versionCode 65 / versionName 2.4.7` 未改）  
分支：`feature/contact-calllog-sync`（独立研究分支，不合并 main，不发布）  
结论：**不建议进入正式版**；原型仅存在于独立 `calllogPrototype` 构建变体。

---

## 1. 独立原型与隔离方式

### 1.1 构建变体隔离

在 `apps/android/app/build.gradle.kts` 新增独立 buildType：

```kotlin
create("calllogPrototype") {
    initWith(getByName("debug"))
    applicationIdSuffix = ".calllogproto"
    versionNameSuffix = "-calllogproto"
    matchingFallbacks += listOf("debug")
    buildConfigField("boolean", "CALL_LOG_SYNC_PROTOTYPE", "true")
}
```

- `defaultConfig` 中 `CALL_LOG_SYNC_PROTOTYPE = false`，其余所有变体（`debug` 测试版、`demo` 演示版、`release` 正式版、`nonMinifiedRelease`、`benchmark`）保持 false。
- 原型安装包 applicationId 为 `com.jiarenxia.app.calllogproto`，与正式版/测试版/演示版三包隔离，不能覆盖真实数据包。
- 原型 `versionName = "2.4.7-calllogproto"` 仅在原型变体加后缀；正式/测试/演示版本号未改。
- 未复制签名密钥、未使用正式发布密钥签名、未发布安装包；本地验证产物为未签名 `app-release-unsigned.apk` 与 debug 签名的原型 APK。

### 1.2 权限清单隔离（关键）

- **主清单 `app/src/main/AndroidManifest.xml` 未新增任何权限。**
- `READ_CALL_LOG` 只写在：  
  `apps/android/app/src/calllogPrototype/AndroidManifest.xml`
- 未声明 `WRITE_CALL_LOG`、`READ_PHONE_STATE`、`READ_CONTACTS`、任何短信/录音/无障碍权限。
- `AndroidCallLogSource` 在非原型变体（`BuildConfig.CALL_LOG_SYNC_PROTOTYPE == false`）下 `hasPermission()` 恒 false、`readSince()` 直接返回空，不触碰系统 `CallLog`。
- 界面入口、页面路由仅在 `BuildConfig.CALL_LOG_SYNC_PROTOTYPE == true` 时显示/注册；「我的」页默认参数也按该 BuildConfig 门控。
- 合并清单实测证明见 [MANIFEST_PROOF.md](MANIFEST_PROOF.md)。

### 1.3 入口与界面流程

入口：仅原型变体显示「我的 → 通话记录同步」（副标题“原型：从系统通话记录补记联系”）。

流程与规则：

1. **默认关闭**；首次/每次主动打开总开关时先弹出用途说明对话框（说明只读取本机通话记录的号码、时间、时长、呼入/呼出类型；不读取短信/聊天/录音；不上传；可关闭；拒绝仍可手动记录），用户点“同意并请求权限/同意并开启”后才请求 `READ_CALL_LOG` 或直接开启。
2. 用户拒绝系统权限或系统撤回权限：开关保持关闭，显示“仍可在人物详情页手动记一条联系”，不崩溃、不强制退出、不反复索权；已有手动记录入口完全不变。
3. 页面提供：
   - 启用开关、自动同步开关（关闭总开关/无权限时禁用）；
   - 同步范围：`近7天 / 近30天 / 近90天`（默认近30天）；
   - 「立即同步」按钮；
   - 上次同步时间；
   - 上次统计：新增 / 重复 / 未匹配 / 存在歧义（界面另提示忽略的未接/拒接/零时长等）；
   - 自动同步已确认/未确认说明。
4. **所有同步都先展示预览**（首次必须预览确认；后续手动同步同样先预览）：预览页显示范围、四项计数、待新增列表（人物名/呼入呼出/时间/时长；最多展开 50 条，其余确认时一并处理）、忽略/隐私说明，底部“取消 / 确认导入 N 条”。确认前不写任何联系记录或同步事件（仅创建本机随机盐以生成稳定事件标识）。
5. 确认导入在单事务中完成；完成后清空预览，界面显示上次同步时间与导入结果计数。
6. 权限被拒绝时手动记录路径保持可用；不依赖通话记录权限的任何正式功能不受影响。

界面截图（合成数据，Roborazzi 生成）：

- 主设置页：`docs/calllog-sync/screenshots/main.png`
- 同步预览页：`docs/calllog-sync/screenshots/preview.png`
- 权限被拒绝/退回手动记录提示：`docs/calllog-sync/screenshots/permission_denied.png`
- 我的页原型入口：`docs/calllog-sync/screenshots/mine_entry.png`

---

## 2. 匹配规则

实现位于 `domain/calllog/PhoneNumbers.kt` 与 `domain/calllog/CallLogSyncPlanner.kt`（纯 JVM，可单测）。

- **号码归一化**：仅允许数字、空格、连字符、括号、点、前导 `+`；
  - `+86` / `0086` / `86` / 国内长途前导 `0` / 本地 11 位手机号统一成 `86` 开头的稳定数字串；
  - 手机号校验 `1[3-9]\d{9}`；座机去掉前导 0 后校验 10–11 位；其他国际号码支持 `+` 与 `00` 前缀，7–15 位；
  - 含字母/过短/非法号码不参与匹配（忽略或不计入有效候选）。
- **只匹配家人档案有效号码的完整归一化结果**；不做末几位、模糊或相似匹配。
- **同一人多个号码**：号码集合按 personId 去重，多个号码命中同一人仍归属该 personId。
- **多人共用号码**：同一归一化号码对应多位家人 → 计入“存在歧义”，**不生成候选、不写入、不擅自归属**。
- **未匹配陌生号码**：只累加“未匹配”计数；号码仅在内存中参与本次计算，**不持久化、不打印日志**。
- **可靠接通依据**：仅 `CallLog.Calls.TYPE` 为 `INCOMING(1)` 或 `OUTGOING(2)` 且 `DURATION > 0`；未接、拒接、屏蔽、语音信箱、外部接听、零时长、未知类型等全部忽略；不读短信、彩信、通讯录、聊天记录、录音，不使用无障碍服务、通知监听或任何权限绕过。
- **时间范围**：`DATE` 在 `now - 7/30/90 天` 到 `now + 60 秒`（允许少量时钟偏差）内；超出范围不参与。
- **不保存原始系统通话记录**：读取的 `SystemCallRecord` 仅在内存中存在，预览/事件元数据不含原始号码；`contact_logs.note` 为 null；只存归一化时间/人物/方向/时长（预览列表）和关联联系记录。

---

## 3. 数据结构与数据库迁移（Room v24 → v25）

Room schema 版本从 24 升到 25，导出 `apps/android/app/schemas/.../25.json`。迁移 `MIGRATION_24_25`：

### 3.1 `contact_logs` 增加来源标识

```sql
ALTER TABLE contact_logs ADD COLUMN source TEXT NOT NULL DEFAULT 'LOCAL';
ALTER TABLE contact_logs ADD COLUMN source_event_id TEXT;
CREATE UNIQUE INDEX index_contact_logs_source_event_id ON contact_logs(source_event_id);
```

- `source`：`LOCAL`（2.4.7 及以前既有/手动记录）、`POST_CALL`（打完电话通知/弹窗确认）、`CALL_LOG_SYNC`（系统通话记录同步）。
- `source_event_id`：同步事件的隐私友好标识（仅 `CALL_LOG_SYNC` 有值；SQLite 唯一索引允许多个 NULL）。
- 旧数据迁移后默认 `LOCAL`、`source_event_id = NULL`，原 id/时间/方法/备注/创建时间不变。

### 3.2 新增 `call_log_sync_events`（幂等 + 删除标记）

| 列 | 类型 | 说明 |
|---|---|---|
| `event_key` | TEXT PK | HMAC 事件标识（32 位十六进制） |
| `person_id` | TEXT NOT NULL | 匹配到的人物 id（无外键，避免删人/删日志丢标记） |
| `status` | TEXT NOT NULL | `IMPORTED` / `USER_DELETED` / `SKIPPED_DUPLICATE` |
| `log_id` | TEXT 可空 | 关联的 `contact_logs.id` |
| `at_millis` | INTEGER NOT NULL | 系统通话发生时间 |
| `created_at` / `updated_at` | INTEGER NOT NULL | 时间戳 |

索引：`person_id`、`log_id`、`at_millis`。事件清理保留 180 天（最大同步范围 90 天，留足余量）。

### 3.3 新增 `call_log_sync_state`（本机随机盐）

单行 `id = 1`，`salt`（32 字节随机数的 Base64）、`updated_at`。用于 HMAC 事件标识，使同一系统记录重复同步得到同一 key，同时数据库不存原始号码。

### 3.4 备份/恢复与清空

- 加密备份 JSON 新增可选字段（不提升 `schemaVersion`，旧版本忽略未知字段）：
  - `callLogSyncEvents`：事件/删除/判重元数据数组；
  - `callLogSyncState`：盐。
  - `contactLogs` 条目可选携带 `source`（非 LOCAL 才写）与 `sourceEventId`。
- 旧备份（无这些键）恢复：事件为空、盐为 null；恢复后下次同步用已有 `contact_logs` 的时间窗一对一判重，不会重复导入备份里已存在的同一次联系。
- 新备份恢复：保留事件状态与盐，删除标记继续有效；`contact_logs` 与事件逐字段往返一致（测试覆盖）。
- **共享文件与碰一碰资料包绝不携带** `contactLogs`、`callLogSyncEvents`、`callLogSyncState`（已有 `includePrivate=false`/默认参数，测试覆盖）。
- 清空所有数据/共享导入/恢复：`clearTables()` 删除 `call_log_sync_events` 与 `call_log_sync_state`；恢复再写回备份值。
- 同步设置（启用、自动、范围、上次同步时间/计数）存于本机 DataStore（`calllog_sync_*` 键），不进备份、不进共享/碰一碰；恢复后默认关闭需重新授权。

---

## 4. 事件标识设计（隐私友好）

- 输入：`系统 _ID | DATE | DURATION | TYPE | 归一化号码`；
- 算法：`HMAC-SHA256(本机随机 32 字节盐, 上述字符串)`，截取前 16 字节输出 32 位十六进制 `event_key`；
- 库中保存的只有 `event_key`：无原始号码、无明文电话；无盐无法离线枚举号码；
- 同一设备同一盐下，同一系统通话记录重复读取得到相同 key，用于幂等去重；
- 盐随加密备份往返，避免备份恢复后同一事件 key 变化导致重复；旧备份无盐时用“同人+电话+时间窗”兜底判重。

---

## 5. 去重与一致性策略

### 5.1 与现有 2.4.7 流程的关系

分析了现有 `PostCallNotifier`、`PostCallReceiver`、`PostCallDeepLinkEffect`、`PostCallPrompt` 与 `ContactRepository`：

- 现有拨号待提示以 `(personId, atMillis)` 为 `PostCallKey`，由通知/弹窗确认调用 `logContact` 插入 `method=CALL` 联系记录；本次修改：
  - `PostCallNotifier` 写记录时标记 `source=POST_CALL`；
  - `PostCallNotifier.logConnected` / `logConnectedFromNotification` 判重：同一人、`method=CALL`、**完全相同 `atMillis`**，或**已有 `source=CALL_LOG_SYNC` 且在 60 秒窗内**（系统通话时间与 App 拨号时刻可能差数秒）；
  - 不会因为 60 秒窗口把本地两次不同真实拨号合并（原回归测试“上一通 10 秒后下一通”仍通过）。
- `ContactRepositoryImpl.logContact`（手动/通知写入）事务内检查：若已有同人 `source=CALL_LOG_SYNC` 的 60 秒内电话记录，则视为同一次呼叫不重复插入；普通本地记录之间不做模糊合并。
- `ContactRepositoryImpl.logCallIfAbsent`（通知确认使用）事务内检查：同一人同 `atMillis` 已有电话记录，或已有 `source=CALL_LOG_SYNC` 的 60 秒内记录 → 返回 false，不插入。

### 5.2 同步计划/写入去重（不按人物+日期）

- 预览规划 `CallLogSyncPlanner.plan`：
  1. 已存在于 `call_log_sync_events` 的事件 key（无论 `IMPORTED`/`USER_DELETED`/`SKIPPED_DUPLICATE`）一律计入重复，不新增；
  2. 对其余候选，与已有 `contact_logs` 中同人、`method=CALL` 记录做**一对一最近匹配**，窗口 60 秒：每条旧记录最多吸收一条系统记录（防止一条旧记录把同一天/相邻两通真实电话都吞掉）；匹配到的记 `duplicateLinks`，计入重复；
  3. 其余为新增；同一天多通、间隔超过 60 秒或一对一匹配后的第二通都保留为新增；
  4. 绝不使用“同人物 + 同日期”去重。
- 确认写入 `applyPreview` 在**单个 Room 事务**内：
  1. 重新读取最新 `contact_logs` 与 `call_log_sync_events`；
  2. 用 `recheckAgainstFreshLogs` 对预览中的新增事件再次一对一判重（防止预览后/并发时手动或通知已写入同一次电话）；
  3. 已存在 key 跳过；新事件插入 `contact_logs`（`source=CALL_LOG_SYNC`、`source_event_id=event_key`、`note=null`）并写 `call_log_sync_events(status=IMPORTED, log_id=...)`；
  4. 预览及事务内新识别到的重复写入 `SKIPPED_DUPLICATE` 标记（关联旧 logId），以后即使旧记录被删也不再重新引入；
  5. 联系人不存在（预览后删人）跳过并计入忽略；
  6. 整个事务提交后记录上次同步时间/计数。
- 并发写入：`contact_logs` 写入都走 Room 事务；同步新事件批内不经过“本地近邻合并”检查（因此同一批 20 秒内的两通真实电话都会写入）；与手动/通知并发时，后执行的事务看到先提交者的记录并通过 `CALL_LOG_SYNC` 来源/精确时间判断去重。测试覆盖：预览后手动插入、8 个并发通知确认、两次连续同步、同一旧记录吸收一条等。
- 反向：先同步导入再点通知「联系上了」或弹窗确认，`ContactRepositoryImpl` 发现 `CALL_LOG_SYNC` 近邻记录即不重复写入（测试覆盖）。

### 5.3 删除策略（不自动重现）

- 用户删除同步记录走 `ContactRepositoryImpl.deleteLog`：同一事务内若 `source_event_id` 非空，把 `call_log_sync_events.status` 置为 `USER_DELETED`，再删 `contact_logs` 行；非同步记录行为不变。
- 下次同步读取系统记录重新计算相同 `event_key`，命中 `USER_DELETED` → 归入重复/抑制，不重新导入。
- 加密备份恢复：`USER_DELETED` 随备份往返；旧备份无事件表时，只能依赖旧备份里的 `contact_logs` 时间窗判重（旧备份本来就不包含已删除记录/标记，属于历史信息缺失，文档明确说明）。
- 180 天后事件元数据清理：最大同步范围仅 90 天，不会重新读到已清理的旧系统记录。

### 5.4 备份恢复重复导入防护

- 新备份：`contactLogs` 带 `source_event_id`，`callLogSyncEvents` 带 `IMPORTED`/`USER_DELETED`/`SKIPPED_DUPLICATE`，`callLogSyncState` 带同一盐 → 恢复后 key 一致，不重复导入，删除标记保留。
- 旧备份：恢复后的旧 `contact_logs` 没有 `source`/`sourceEventId`（默认 LOCAL/null），但时间窗一对一判重仍会把与已有记录对应的系统通话识别为重复。
- 联系人/备份恢复事务：恢复前 `clearTables()` 清空同步表，恢复时写入备份中的同步表；共享导入 `includePrivate=false` 不恢复同步表。

---

## 6. 自动同步（可选、尽力而为）

- 仅当 `启用 && 自动同步 && 已授予权限 && 首次预览已确认` 时，`CallLogSyncScheduler` 向 WorkManager 注册唯一周期任务 `calllog-sync-prototype-periodic`：
  - 周期 6 小时，flex 1 小时（满足 WorkManager 最小 15 分钟约束）；
  - 指数退避重试（30 秒起），失败由 Worker 返回 `Result.retry()`；
  - 不申请精确闹钟、不开前台服务、不常驻。
- 首次同步前（`firstSyncConfirmed=false`）自动任务不会写入数据；用户必须先手动触发预览并确认一次，之后自动同步才会执行。
- 权限被撤回/关闭：Worker 检查 `hasPermission()` 为 false 直接成功退出不崩溃、不自动弹权限；界面 `ON_RESUME` 检测到权限被收回时自动关闭开关、取消周期任务并提示“自动同步已暂停；仍可手动记录”。
- 进程重启/设备重启：WorkManager 持久化任务由系统恢复；界面再次打开时 `refreshPermissionAndSchedule()` 重新校准。
- 省电/厂商限制：Doze/App Standby 与 HyperOS/OriginOS/ColorOS 后台策略可能延迟或阻止执行；**不承诺实时**，界面文案明确“约每 6 小时检查一次；系统省电策略可能延迟，不保证实时”。
- 同步失败（数据库/IO 异常）：Worker 按退避重试；`SecurityException`/权限缺失不重试；无号码/通话数据日志输出。

---

## 7. 隐私与数据安全

- 默认关闭；用户主动开启前必须阅读用途说明并同意，才请求 `READ_CALL_LOG`；可随时关闭。
- 全部识别/匹配/去重在本机完成；不新增网络权限/不发起任何网络请求；不上传。
- 不打印电话号码、通话时间/时长/内容；不读取短信/彩信/通讯录/聊天记录/录音；不使用无障碍、通知监听、录音或绕过系统权限的方法。
- 数据库不保存原始系统通话记录和未匹配/歧义号码；`contact_logs.note` 不写号码；同步事件只有 HMAC 摘要；匹配列表仅预览内存态。
- 共享文件、碰一碰资料包不含联系记录与同步元数据；加密备份可选携带最小同步元数据（盐/摘要/状态），仍为 AES/GCM 加密备份。
- 测试全部使用合成姓名与合成记录（“我/妈妈/爸爸”、`13800138000` 等示例号码）；Fake `CallLogSource`；未读取当前连接真机的任何真实通话记录。

---

## 8. 合成数据测试与验证结果

### 8.1 自动化测试

新增/相关测试：

- `PhoneNumbersTest`：+86 / 0086 / 86 / 空格 / 连字符 / 括号 / 座机 0 前缀 / 国际号码；非法号码拒绝。
- `CallLogSyncPlannerTest`：只匹配完整归一化号码、同一人多号码、多人共用号码歧义不归属、陌生号码不保存且不末位匹配、未接/拒接/取消/零时长忽略、7/30/90 天范围、60 秒一对一判重、同一天多通不合并、已同步事件不新增、HMAC 事件标识稳定且不含原始号码格式、fresh recheck。
- `CallLogSyncRepositoryTest`：默认关闭与权限拒绝返回权限缺失；预览不写库、确认后计数与来源；二次同步全重复；删除同步记录不重现；通知确认 ↔ 同步双向去重；预览后手动插入/并发通知确认不重复；同一天近距两通都导入；一条旧记录只吸收一条；自动同步首次未确认不写、确认后生效、关闭自动不跑、权限撤回；备份往返保留幂等/删除标记/盐；共享与碰一碰不含联系历史及同步元数据。
- `CallLogSyncViewModelTest`：默认关闭、先说明用途、同意后才开启、拒绝权限提示退回手动记录、预览不写入、确认后显示计数、系统收回权限自动暂停、范围/自动开关持久化。
- `CallLogSyncShotsTest`：主设置页、同步预览、权限拒绝、我的页入口截图（合成数据）。
- 既有回归：`PostCallNotifierTest` 保留原“上一通 10 秒后下一通两通都记”用例并新增“同步导入后通知/弹窗不重复”；`MigrationTest` 全链迁移 + 新增 v24→v25 断言旧记录默认 `LOCAL`、新列/表/唯一索引可用；`BackupManagerTest`、`ShareTest` 等备份/共享回归通过。

完整验证命令（在 `apps/android` 下）：

```bat
gradlew.bat :app:testDebugUnitTest :core:kinship:test :core:model:test :app:lintDebug :app:assembleDebug :app:assembleRelease :app:assembleCalllogPrototype
```

结果：`BUILD SUCCESSFUL`；lint 报告 `48 warnings and 6 hints`、**0 errors**；全部单元测试通过（1516+ 用例，含新增用例；详细报告 `app/build/reports/tests/`）。  
说明：完整测试中 `CallLogSyncPlannerTest` 使用 Robolectric + `@ConscryptMode(OFF)` 规避 Robolectric 与 JVM HMAC 的 Conscrypt 兼容问题，生产代码仍用标准 `javax.crypto.Mac`。

### 8.2 隔离验证说明

- 使用合成通话记录与 Fake `CallLogSource` 在 Robolectric 隔离 JVM 中验证仓库/ViewModel/界面截图；未在真机读取真实通话记录；未复制/导出真机家庭数据库。
- 隔离模拟器冒烟：在 `jrx_a` AVD（Android 16 / API 36，Google Play x86_64 镜像）安装本地 `calllogPrototype` APK，确认清单仅含预期权限、`pm grant`/`dumpsys package` 可验证 `READ_CALL_LOG` 授权状态，并成功恢复合成的 `testdata/jrx_test_family.jrxb`（55 位合成家人、密码 `test1234`）。模拟器过程未读取任何真实设备或真实通话记录；完整同步链路由合成/Fake 单测覆盖。
- 本地构建了 `calllogPrototype` APK 与未签名 release APK 用于检查合并清单，但**未安装到连接真机、未发布**；原型 APK 仅以独立 applicationId `.calllogproto` 与正式/测试/演示包隔离。

---

## 9. 权限与合并清单证明

运行：

```bat
gradlew.bat :app:processDebugMainManifest :app:processReleaseMainManifest :app:processDemoMainManifest :app:processCalllogPrototypeMainManifest
```

结果（详见 [MANIFEST_PROOF.md](MANIFEST_PROOF.md)）：

| 变体 | 合并清单包含 `READ_CALL_LOG` | 说明 |
|---|---|---|
| `debug`（测试版） | **否** | 权限本身不增加，入口隐藏 |
| `demo`（演示版） | **否** | 同上 |
| `release`（正式版） | **否** | 最终合并清单无新增敏感权限 |
| `calllogPrototype`（独立原型） | 是 | 仅此变体经 `src/calllogPrototype/AndroidManifest.xml` 合并声明 |

正式版最终合并清单中没有 `READ_CALL_LOG` / `WRITE_CALL_LOG` / `READ_PHONE_STATE` / 短信等新增权限；原型也未声明 `WRITE_CALL_LOG`、短信、通讯录、录音、无障碍权限。

---

## 10. 限制与后续建议

- 无法可靠实现/不宣称的能力：Android 10+ 非默认拨号应用不保证能获得 `READ_CALL_LOG`（安装器硬受限允许列表）；国内商店不保证过审；不保证后台实时同步；不保证所有 VoIP 通话进入系统 CallLog；旧备份无法恢复已删除事件标记（历史格式不含）。
- 后续若走独立增强版：先完成目标商店权限合规预审、真机（小米/vivo/OPPO/荣耀等）权限与省电策略实测、隐私政策更新与独立签名/发布流程；否则保持本分支为研究原型，不合并 main。
- 正式版结论：**不进入正式版**；保留现有手动记录与「打完电话记一笔」。
