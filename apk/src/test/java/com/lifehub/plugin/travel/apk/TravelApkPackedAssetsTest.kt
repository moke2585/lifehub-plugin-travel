package com.lifehub.plugin.travel.apk

import com.lifehub.app.plugins.TravelPlugin
import com.lifehub.pluginapi.PluginApkProtocol
import com.lifehub.pluginapi.PluginPageDataRequest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** provider 通过压缩资产（.tzc / .gz）读取地图与地区索引。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TravelApkPackedAssetsTest {

    @Test
    fun providerReadsCompactMapAndGzippedRegionIndex() {
        val provider = Robolectric.buildContentProvider(TravelApkProvider::class.java).create().get().apply {
            callerEnvironment = object : CallerEnvironment {
                override val callingPackage: String? = null
                override val callingUid: Int = 1
                override val myUid: Int = 1
                override val selfPackage: String = "com.lifehub.plugin.travel"
                override val isDebugBuild: Boolean = true
                override fun signatureSha256(packageName: String): String? = null
            }
        }

        // 地区搜索数据源读取 regions.json.gz
        val searchRequest = PluginPageDataRequest(
            pluginId = TravelPlugin.PLUGIN_ID,
            pageId = "region_search",
            sourceId = TravelPlugin.SOURCE_REGION_SEARCH,
            params = mapOf("query" to "杭州"),
        )
        val searchBundle = provider.call(
            PluginApkProtocol.METHOD_DATA,
            PluginApkProtocol.json.encodeToString(searchRequest),
            null,
        )
        assertTrue(
            searchBundle.getString(PluginApkProtocol.KEY_ERROR).orEmpty(),
            searchBundle.getBoolean(PluginApkProtocol.KEY_OK),
        )
        val searchJson = searchBundle.getString(PluginApkProtocol.KEY_JSON)
        assertNotNull(searchJson)
        assertTrue(searchJson!!.contains("杭州市"))

        // 全国地图数据源读取 china.json.tzc，大响应经分片返回
        val mapRequest = PluginPageDataRequest(
            pluginId = TravelPlugin.PLUGIN_ID,
            pageId = "map",
            sourceId = TravelPlugin.SOURCE_CHINA_MAP,
        )
        val mapBundle = provider.call(
            PluginApkProtocol.METHOD_DATA,
            PluginApkProtocol.json.encodeToString(mapRequest),
            null,
        )
        assertTrue(
            mapBundle.getString(PluginApkProtocol.KEY_ERROR).orEmpty(),
            mapBundle.getBoolean(PluginApkProtocol.KEY_OK),
        )
        assertNotNull(mapBundle.getString(PluginApkProtocol.KEY_TRANSFER))
        assertTrue(mapBundle.getInt(PluginApkProtocol.KEY_CHUNKS) > 0)

        // 数据版本数据源读取元信息
        val versionRequest = PluginPageDataRequest(
            pluginId = TravelPlugin.PLUGIN_ID,
            pageId = "data_settings",
            sourceId = TravelPlugin.SOURCE_DATA_VERSION,
        )
        val versionBundle = provider.call(
            PluginApkProtocol.METHOD_DATA,
            PluginApkProtocol.json.encodeToString(versionRequest),
            null,
        )
        assertTrue(
            versionBundle.getString(PluginApkProtocol.KEY_ERROR).orEmpty(),
            versionBundle.getBoolean(PluginApkProtocol.KEY_OK),
        )
        val versionJson = versionBundle.getString(PluginApkProtocol.KEY_JSON)
        assertNotNull(versionJson)
        assertTrue(versionJson!!.contains("内置数据版本"))
        assertTrue(versionJson.contains("2026-12-20"))
    }
}
