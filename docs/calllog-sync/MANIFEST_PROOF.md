# 正式版/测试版/演示版合并清单权限隔离证明

日期：2026-12-20  
基线：2.4.7（versionCode 65，versionName 2.4.7 未改）

## 命令

在 `apps/android` 目录执行：

```bat
gradlew.bat :app:processDebugMainManifest :app:processReleaseMainManifest :app:processDemoMainManifest :app:processCalllogPrototypeMainManifest
```

检查路径：

- `app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`
- `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`
- `app/build/intermediates/merged_manifest/demo/processDemoMainManifest/AndroidManifest.xml`
- `app/build/intermediates/merged_manifest/calllogPrototype/processCalllogPrototypeMainManifest/AndroidManifest.xml`

## 检查结果

| 变体 | `android.permission.READ_CALL_LOG` | `WRITE_CALL_LOG` | `READ_PHONE_STATE` | 短信/通讯录/录音/无障碍新增权限 |
|---|---|---|---|---|
| `debug`（测试版） | 不存在 | 不存在 | 不存在 | 无 |
| `demo`（演示版） | 不存在 | 不存在 | 不存在 | 无 |
| `release`（正式版） | 不存在 | 不存在 | 不存在 | 无 |
| `calllogPrototype`（独立原型） | 存在（仅此变体） | 不存在 | 不存在 | 无 |

## 正式版合并清单实际权限列表（release）

以下为 `release` 合并清单中出现的全部 `android.permission.*` 字符串：

```text
android.permission.ACCESS_NETWORK_STATE
android.permission.BIND_JOB_SERVICE
android.permission.BIND_NFC_SERVICE
android.permission.BIND_REMOTEVIEWS
android.permission.DUMP
android.permission.FOREGROUND_SERVICE
android.permission.INTERNET
android.permission.NFC
android.permission.POST_NOTIFICATIONS
android.permission.RECEIVE_BOOT_COMPLETED
android.permission.REQUEST_INSTALL_PACKAGES
android.permission.SCHEDULE_EXACT_ALARM
android.permission.VIBRATE
android.permission.WAKE_LOCK
```

（其中多数为原有依赖库/既有功能声明；本次原型新增的 `READ_CALL_LOG` **完全不在正式版、测试版、演示版合并清单中**。）

## 隔离手段

1. `apps/android/app/src/main/AndroidManifest.xml` 未改，未添加通话记录权限；
2. 仅新增 `apps/android/app/src/calllogPrototype/AndroidManifest.xml` 声明 `READ_CALL_LOG`；
3. 原型 buildType `calllogPrototype` 独立 applicationId（`com.jiarenxia.app.calllogproto`）与独立版本名后缀（`2.4.7-calllogproto`）；
4. 界面入口/导航路由与数据源读取均受 `BuildConfig.CALL_LOG_SYNC_PROTOTYPE` 门控（其他变体编译期常量 false，入口隐藏、数据源直接返回空）。

## 版本号与发布核对

- `apps/android/app/build.gradle.kts` 中 `versionCode = 65`、`versionName = "2.4.7"` 未改；
- 未合并 main，未推送 main，未上传/发布任何安装包；
- 本地 release 产物为未签名 `app-release-unsigned.apk`（worktree 未复制正式签名密钥）。
