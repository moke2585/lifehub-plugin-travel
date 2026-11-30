# 贡献指南

本仓库是 LifeHub 的第一方插件仓库。提交规范、分支策略与发布流程与宿主仓库一致，详见 [LifeHub CONTRIBUTING](https://github.com/moke2585/lifehub/blob/main/CONTRIBUTING.md)。

## 提交格式

```text
[type]: 内容
```

常用类型：`feat`、`fix`、`chore`、`docs`、`refactor`、`test`、`build`、`ci`。

示例：

```text
[feat]: 新增城市评分榜
[fix]: 修复导出 PNG 分片校验
[docs]: 更新地图资产授权说明
```

## 提交前检查

在本仓库与 `lifehub` 同级的前提下：

```powershell
cd ..\lifehub
.\gradlew.bat :plugins:travel:testDebugUnitTest
.\gradlew.bat :dev-harness:validatePlugins
```

涉及地图资产、分片、数据 schema 或 APK provider 的改动，需要同步 README，并在真机验证地图加载、评分、导出与迁移。

## 版本与发布

- `manifest.json` 的 `version` 与 `apk/build.gradle.kts` 的 `versionName` 必须一致。
- 发布前提升 `versionCode`，保持单调递增。
- 推送 `v*` 标签触发 Release；不要在本地提交签名材料。
