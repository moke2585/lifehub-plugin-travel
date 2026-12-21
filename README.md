# 旅迹插件（LifeHub）

[LifeHub](https://github.com/moke2585/lifehub) 的第一方旅行足迹插件，以独立 headless APK 分发。按“中国 → 省 → 市 → 区县”逐级点亮地区，为地区打五星评分、写下多条旅行评论，并生成评分榜与高清地图。

| 项 | 值 |
|---|---|
| 插件 ID | `com.lifehub.plugin.travel` |
| APK 包名 | `com.lifehub.plugin.travel` |
| Provider authority | `com.lifehub.plugin.travel.provider` |
| 版本 | 3.1.1（versionCode 4） |
| 插件 SDK | 1（`minHostVersion=1`） |
| 数据 schema | 3 |
| 页面 | 8 |
| 能力 | `ui.action`、`storage.private` |
| APK 协议 | v2（大响应分片） |

## 功能

- 全国地图：同时绘制省界与市界，点击省份进入省页；南海诸岛九段线插图。
- 逐级下钻：34 个省级区域、370 个城市；城市页展示区县边界，直筒子市/省直辖单位展示乡镇街道。
- 点亮：已点亮地区以深绿色填充；一级页只显示省名与省评分。
- 地区评分：五星控件，同一地区只保留一个评分并可修改；未点亮也可以评分。
- 评分聚合：市评分 = 下属已点亮且有评分的区县均分；省评分 = 下属已点亮且有评分的市均分。
- 旅行评论：一个地区可有多条文字评论，可删除；不影响点亮与评分；评论列表支持搜索、按地区/评分筛选与分页。
- 评分榜：分省榜、市榜、县区榜，只收录已评分地区，并提示已点亮未评分数量。
- 地区搜索：按名称直达省/市/区县，可直接点亮或进入评分、评论。
- 地图缩放：双指缩放、拖动、倍率滑块与复位。
- 导出：一级页导出 3288×2747 PNG，左下角标注导出日期，保存到系统相册；足迹海报（1080×1440 PNG）写入缓存后经宿主 `shareFile` 设备服务调起系统分享面板，分享不可用时回退为保存到相册。
- 数据与更新：展示内置行政区划数据版本、更新记录与已合并版本，新数据版本按地区编码合并并保留用户点亮/评分/评论。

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
| `data_settings` | 数据与更新 |

## 数据与迁移

旧版内置形态的数据保存在宿主 `PluginStorage`，首次安装 APK 时迁移以下集合：

| 集合 | 内容 |
|---|---|
| `travel_places` | 已点亮地区 |
| `travel_ratings` | 地区五星评分 |
| `travel_reviews` | 旅行评论 |

`dataSchemaVersion = 3`：v1 备注转为未评分评论，v2 随评评分聚合为地区评分，点亮记录保持不变；重复迁移不会产生重复数据。

当前 APK 形态使用插件自己的 SQLite，数据库不暴露给宿主；宿主备份通过 provider 的 `exportBackup` / `importBackup` 读写 `PluginDataSnapshot`。迁移成功后旧数据库保留；卸载 APK 会删除插件数据库，重新安装后可从宿主旧库再次迁移。

## 地图资产与授权

```text
src/main/assets/plugins/com.lifehub.plugin.travel/data/
├── china.json.tzc      # 全国省界/市界（紧凑二进制，读取时解码为 JSON）
├── regions.json.gz     # 地区搜索索引与数据版本（gzip）
├── provinces/          # 省级地图（*.json.tzc）
└── cities/             # 城市/区县地图（*.json.tzc）
```

地图与索引资产经 `CompactAssetCodec` 压缩为 `.tzc` / `.gz`，406 个文件约 1.15 MB；APK 构建时对 `tzc`/`gz` 设置 `noCompress`，并在 release 开启 R8 与资源收缩（约 1.88 MB）。

- 省、市、区县边界主要来自 [阿里云 DataV GeoAtlas](https://geo.datav.aliyun.com/areas_v3/bound/)。
- 缺少区县的直筒子市与省直辖县级单位（东莞、中山、儋州、嘉峪关、天门、石河子、五家渠、北屯、铁门关、昆玉）使用 [OpenStreetMap](https://www.openstreetmap.org/copyright) 的乡镇街道边界（© OpenStreetMap contributors，[ODbL](https://opendatacommons.org/licenses/odbl/)）。
- 所有地图均为离线资产，插件不声明网络权限，运行时无在线请求。

## 仓库结构

```text
lifehub-plugin-travel/
├── build.gradle.kts                 # :plugins:travel，插件共享库
├── src/main/java/com/lifehub/app/plugins/TravelPlugin.kt
├── src/main/assets/plugins/com.lifehub.plugin.travel/
│   ├── manifest.json
│   ├── pages/*.json
│   └── data/                        # 414 个地图资产
├── src/test/java/com/lifehub/app/plugins/TravelPluginTest.kt
└── apk/                             # :plugins:travel-apk，headless APK
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        └── java/com/lifehub/plugin/travel/apk/
            ├── TravelApkProvider.kt
            └── TravelApkStorage.kt
```

宿主不再内置旅迹；`:plugins:travel` 作为共享库被 APK 引用，manifest、页面与地图资产随 APK 打包，由 provider 读取并返回给宿主。

## 构建与测试

本仓库独立构建（ADR-0016）：通过 Maven 构件依赖宿主发布的插件 SDK（版本见 gradle.properties 的 lifehubSdkVersion），无需检出宿主或其他插件仓库。

```powershell
# 单元测试 + 包自检（dev-harness 校验 manifest 与页面 schema）
.\gradlew.bat testDebugUnitTest

# 调试 APK（含全部地图资产，约 5.6 MB）
.\gradlew.bat :plugins:travel-apk:assembleDebug

# 签名的发布 APK（需要 lifehub.release.* 或 LIFEHUB_RELEASE_* 签名配置）
.\gradlew.bat :plugins:travel-apk:assembleRelease
```

产物：

- Debug：`apk/build/outputs/apk/debug/travel-apk-debug.apk`
- Release：`apk/build/outputs/apk/release/travel-apk-release.apk`

## APK 运行与分片

旅迹使用 APK 协议 v2：

- 全国地图 `data` 响应约 915 KB，provider 分 4 片返回；宿主按 256 KiB 分片拉取并校验 SHA-256。
- 导出 PNG action 响应约 4.4 MB，分 17 片；宿主合并后保存到相册。
- 足迹海报分享：插件把 PNG 写入缓存并用 `${applicationId}.fileprovider` 生成只读 URI，经宿主设备服务 `shareFile` 由前台宿主调起系统分享面板；插件进程没有可见 Activity，直接 `startActivity` 会被 Android 10+ 后台启动限制拦截。
- 单次 Binder 请求仍为 512 KiB；单次传输上限 32 MiB。
- 地图资产全部随 APK 离线分发，插件不声明网络权限。

协议细节见 [APK 插件契约](https://github.com/moke2585/lifehub/blob/main/docs/apk-plugin-v1.md)。

## 安装与迁移

```powershell
adb install -r lifehub-plugin-travel\apk\build\outputs\apk\debug\travel-apk-debug.apk
```

- 首次发现 APK 后，宿主把旧内置的 `travel_places`、`travel_ratings`、`travel_reviews` 导出为 `PluginDataSnapshot` 并导入插件数据库。
- 迁移失败（例如数据超过 512 KiB）时旧库保留，不写入空数据。
- 卸载 APK 后宿主不再保留入口；重新安装后再次迁移或通过备份恢复。
- Debug 与 Release 使用不同签名，切换时需先卸载旧包。

## 发布

推送 `v*` 标签（或手动触发）运行 [.github/workflows/release.yml](.github/workflows/release.yml)。工作流自 ADR-0016 起独立构建，不再检出宿主；所需 Secrets 不变（四个签名 Secrets）：

1. 校验标签、`apk/build.gradle.kts` 的 `versionName` 与 manifest 的 `version` 一致；
2. 使用与宿主相同的签名配置构建 `:plugins:travel-apk:assembleRelease`；
3. 用 `apksigner` 验签，生成 `plugin-release.json`；
4. 上传 APK、`.sha256` 与 `plugin-release.json` 到 GitHub Release。

需要配置 Secrets：`LIFEHUB_KEYSTORE_BASE64`、`LIFEHUB_RELEASE_STORE_PASSWORD`、`LIFEHUB_RELEASE_KEY_ALIAS`、`LIFEHUB_RELEASE_KEY_PASSWORD`。索引仓库扫描 Release 后开 PR，合并后签名 `registry.json`。

## 文档

- [插件开发指南](https://github.com/moke2585/lifehub/blob/main/docs/plugin-development.md)
- [插件 API](https://github.com/moke2585/lifehub/blob/main/docs/api.md)
- [APK 插件契约](https://github.com/moke2585/lifehub/blob/main/docs/apk-plugin-v1.md)
- [页面 schema v1](https://github.com/moke2585/lifehub/blob/main/docs/plugin-schema-v1.md)
