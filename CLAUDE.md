# CLAUDE.md — 旅迹插件

本文件供 AI 助手快速理解本仓库。开始前同时阅读 `README.md` 与宿主 [CLAUDE.md](https://github.com/moke2585/lifehub/blob/main/CLAUDE.md)。

## 项目定位

LifeHub 第一方旅行足迹插件，以独立 headless APK 分发。宿主渲染页面，插件通过 `ContentProvider` 提供 manifest、页面、action、data 与备份。旅迹是首个使用 APK 协议 v2 分片传输的插件。

- 插件 ID / APK 包名：`com.lifehub.plugin.travel`
- Provider authority：`com.lifehub.plugin.travel.provider`
- 版本 3.1.1（versionCode 4），数据 schema 3
- 页面 8（含 `data_settings` 数据与更新），action 7，data handler 13
- 能力：`ui.action`、`storage.private`
- APK 协议 v2（大响应分片，单次传输上限 32 MiB）
- 足迹海报分享经宿主设备服务 `shareFile`（插件不能直接 `startActivity` 拉起分享面板）

## 模块与关键文件

| 路径 | 作用 |
|---|---|
| `build.gradle.kts` | `:plugins:travel` 共享库 |
| `src/main/java/com/lifehub/app/plugins/TravelPlugin.kt` | 模块入口、action/data、地图构建、PNG 导出 |
| `src/main/assets/plugins/com.lifehub.plugin.travel/manifest.json` | manifest、页面、小组件、搜索 |
| `src/main/assets/plugins/com.lifehub.plugin.travel/pages/*.json` | 8 个页面 |
| `src/main/assets/plugins/com.lifehub.plugin.travel/data/` | 406 个压缩地图/索引资产（`*.tzc`、`regions.json.gz`），约 1.15 MB |
| `src/test/java/com/lifehub/app/plugins/TravelPluginTest.kt` | 12 项单元测试 |
| `apk/build.gradle.kts` | `:plugins:travel-apk` application |
| `apk/src/main/java/com/lifehub/plugin/travel/apk/TravelApkProvider.kt` | provider + 分片 |
| `apk/src/main/java/com/lifehub/plugin/travel/apk/TravelApkStorage.kt` | 插件自有 SQLite |

`TravelPlugin.kt` 关键区段：

- L160–L205：模块入口、数据源、页面、action 常量
- L225–L285：v1/v2 → v3 数据迁移
- L501–L522：`exportChinaMap`，3072px PNG
- L546–L598：`loadChinaMap`，全国省/市地图
- L600–L723：省/市地图
- L1346+：`renderChinaMapPng`

## 数据

| 集合 | 内容 |
|---|---|
| `travel_places` | 已点亮地区 |
| `travel_ratings` | 地区五星评分 |
| `travel_reviews` | 旅行评论 |

APK 使用自有 SQLite；宿主备份通过 `exportBackup` / `importBackup` 交换 `PluginDataSnapshot`。旧内置库由宿主 `TravelApkMigration` + `TravelLegacyMigration` 读取、升级到 v3 后导入。

## 地图与导出

- 全国地图 `loadChinaMap` 返回约 915 KB JSON（34 省 + 372 市、32,832 个点），provider 分 4 片。
- 导出 PNG 约 4.4 MB JSON，分 17 片。
- 分片规则由宿主 `PluginApkTransfer` 与插件 `ApkTransferStore` 共同实现：256 KiB/片、SHA-256 校验、32 MiB 上限。
- 地图资产离线，插件不声明网络权限。

## 构建与测试

本仓库独立构建（ADR-0016）：通过 Maven 构件依赖宿主发布的插件 SDK（版本见 gradle.properties 的 lifehubSdkVersion），无需检出宿主或其他插件仓库：

```powershell
.\gradlew.bat testDebugUnitTest      # 单元测试 + 包自检（dev-harness 校验 manifest 与页面 schema）
.\gradlew.bat :plugins:travel-apk:assembleDebug
```

产物：`apk/build/outputs/apk/debug/travel-apk-debug.apk`（约 5.6 MB，含 414 个资产）。

## 发布

- `manifest.version` 与 `apk/build.gradle.kts` 的 `versionName` 一致。
- 发布前提升 `versionCode`。
- 推送 `v*` 标签运行 `.github/workflows/release.yml`；工作流自 ADR-0016 起独立构建，不再检出宿主；所需 Secrets 不变（四个签名 Secrets）。
- 索引扫描 PR 合并后签名 `registry.json`。

## 约定与陷阱

- 不要裁剪全国地图的市级数据；协议 v2 分片已覆盖大响应。若新增更大数据，先确认 `< 32 MiB`。
- 不要改变地图资产路径或 `data` 集合名，除非同步 `TravelPlugin`、宿主迁移与 README。
- `TravelPlugin` 依赖 `androidx.core.graphics.createBitmap/withClip`；APK 模块必须保留 `androidx.core.ktx`。
- 导出 PNG 走 action 响应分片；不要改成宿主文件读取或降低分辨率来规避协议。
- 数据 schema 变更需同时更新宿主 `TravelLegacyMigration` 与迁移测试。
- 地图授权见 README；不要移除 DataV/OSM 署名。

## 提交格式

```text
[feat]: 新增城市评分榜
[fix]: 修复导出 PNG 分片校验
[docs]: 更新地图资产授权说明
```
