# AGENTS.md — 旅迹插件

本文件约束 AI 助手在本仓库的工作方式。开始前先读 `CLAUDE.md`、`README.md`、宿主 `docs/apk-plugin-v1.md` 与 `docs/api.md`。

## 工作流程

1. 确认改动属于插件层（地图、页面、handler、分片、导出）。
2. 修改地图/数据/页面时同步 `TravelPlugin.kt`、`manifest.json`、`pages/*.json` 与 README。
3. 先改/加 `TravelPluginTest`，再改实现。
4. 运行验证。
5. 真机验证地图加载、评分、导出与迁移。
6. 按 `[type]: 内容` 提交。

## 验证

```powershell
cd ..\lifehub
.\gradlew.bat :plugins:travel:testDebugUnitTest
.\gradlew.bat :dev-harness:validatePlugins
.\gradlew.bat :plugins:travel-apk:assembleDebug
```

真机：

- 全国地图加载：`apk_plugin_transfer chunks=4 bytes≈915624`。
- 导出 PNG：`apk_plugin_transfer chunks≈17 bytes≈4392550`，文件保存到 `Pictures/LifeHub/`。
- 旧内置库迁移：`travel_apk_migration_done records=...`。
- 卸载/重装：宿主不保留入口；重装后再次迁移。

## 禁止

- 不要为了规避 512 KiB 而裁剪全国地图市级数据；协议 v2 分片已覆盖。
- 不要降低导出分辨率或改成宿主文件读取，除非先改协议并同步宿主。
- 不要改变 `travel_places` / `travel_ratings` / `travel_reviews` 集合名、地图资产路径或 `dataSchemaVersion`，除非同步宿主 `TravelLegacyMigration` 与测试。
- 不要移除 DataV/OpenStreetMap 署名。
- 不要提交 keystore、口令或 GitHub Secrets。
- 不要跨仓库混提交。

## 提交格式

```text
[feat]: 新增城市评分榜
[fix]: 修复导出 PNG 分片校验
[docs]: 更新地图资产授权说明
```
