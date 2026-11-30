# 旅迹插件（LifeHub）

[LifeHub](https://github.com/moke2585/lifehub) 的第一方旅行足迹插件。按“中国 → 省 → 市 → 区县”逐级点亮地区，为地区打五星评分、写下多条旅行评论，并生成评分榜与高清地图。

| 项 | 值 |
|---|---|
| 插件 ID | `com.lifehub.plugin.travel` |
| 名称 | 旅迹 |
| 版本 | 3.0.0 |
| 插件 SDK | 1（`minHostVersion=1`） |
| 数据 schema | 3 |
| 页面 | 7 |
| 能力 | `ui.action`、`storage.private` |

## 功能

- 全国地图：同时绘制省界与市界，点击省份进入省页；南海诸岛九段线插图。
- 逐级下钻：34 个省级区域、370 个城市；城市页展示区县边界，东莞、中山、儋州、嘉峪关、天门、石河子、五家渠、北屯、铁门关、昆玉等直筒子市/省直辖单位展示乡镇街道。
- 点亮：已点亮地区以深绿色填充；一级页只显示省名与省评分。
- 地区评分：五星控件，同一地区只保留一个评分并可修改；未点亮也可以评分。
- 评分聚合：市评分 = 下属已点亮且有评分的区县均分；省评分 = 下属已点亮且有评分的市均分。
- 旅行评论：一个地区可有多条文字评论，可删除；不影响点亮与评分。
- 评分榜：分省榜、市榜、县区榜，只收录已评分地区，并提示已点亮未评分数量。
- 地区搜索：按名称直达省/市/区县，可直接点亮或进入评分、评论。
- 地图缩放：双指缩放、拖动、倍率滑块与复位。
- 导出：一级页导出 3288×2747 PNG，左下角标注导出日期，保存到系统相册。

## 页面

| 页面 ID | 标题 |
|---|---|
| `map` | 旅行足迹 |
| `province` | 省份足迹 |
| `city` | 城市足迹 |
| `place` | 地区详情 |
| `reviews` | 我的评论 |
| `ranking` | 评分榜 |
| `region_search` | 搜索地区 |

## 数据

旧版内置形态的数据保存在宿主 `PluginStorage`，首次安装 APK 时按以下集合迁移：

| 集合 | 内容 |
|---|---|
| `travel_places` | 已点亮地区 |
| `travel_ratings` | 地区五星评分 |
| `travel_reviews` | 旅行评论 |

`dataSchemaVersion = 3`：v1 备注转为未评分评论，v2 随评评分聚合为地区评分，点亮记录保持不变；重复迁移不会产生重复数据。

当前 APK 形态使用插件自己的 SQLite，数据库不暴露给宿主；宿主备份通过 provider 的 `exportBackup` / `importBackup` 读写 `PluginDataSnapshot`。迁移成功后旧数据库保留作为回滚保险。

## 地图资产与授权

```text
src/main/assets/plugins/com.lifehub.plugin.travel/data/
├── china.json          # 全国省界/市界
├── regions.json        # 地区搜索索引
├── provinces/          # 省级地图
└── cities/             # 城市/区县地图
```

- 省、市、区县边界主要来自 [阿里云 DataV GeoAtlas](https://geo.datav.aliyun.com/areas_v3/bound/)。
- 缺少区县的直筒子市与省直辖县级单位（东莞、中山、儋州、嘉峪关、天门、石河子、五家渠、北屯、铁门关、昆玉）使用 [OpenStreetMap](https://www.openstreetmap.org/copyright) 的乡镇街道边界（© OpenStreetMap contributors，[ODbL](https://opendatacommons.org/licenses/odbl/)）。
- 所有地图均为离线资产，插件不声明网络权限，运行时无在线请求。

## 构建与测试

本仓库不能单独构建：`plugin-api`、`plugin-runtime` 与宿主构建脚本位于同级宿主仓库。请把本仓库与 `lifehub` 放在同一父目录。

```powershell
cd ..\lifehub

# 插件单元测试（12 项）
.\gradlew.bat :plugins:travel:testDebugUnitTest

# 插件包校验
.\gradlew.bat :dev-harness:validatePlugins

# 构建旅迹 APK（含全部地图资产）
.\gradlew.bat :plugins:travel-apk:assembleDebug
```

## 分发形态

旅迹以独立 headless APK 插件分发。APK 插件协议 v2 支持大响应分片：单次 Binder 仍限制 512 KiB，provider 会把全国地图、导出 PNG 等大响应对应到分片传输，宿主逐块读取并按 SHA-256 校验，单次传输上限 32 MiB。地图资产全部随 APK 离线分发，插件不声明网络权限。

安装 APK 后，宿主首次启动会把旧内置 `travel_places`、`travel_ratings`、`travel_reviews` 导出为 `PluginDataSnapshot` 并导入插件数据库；迁移成功前不切换入口。契约见 [APK 插件契约 v1](https://github.com/moke2585/lifehub/blob/main/docs/apk-plugin-v1.md)。

开发文档：[插件开发指南](https://github.com/moke2585/lifehub/blob/main/docs/plugin-development.md)
