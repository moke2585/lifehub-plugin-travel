package com.lifehub.app.plugins

import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 紧凑地图资产编码往返，以及仓库内打包数据完整性校验。 */
class CompactAssetCodecTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val dataDir = File("src/main/assets/plugins/com.lifehub.plugin.travel/data")

    @Test
    fun mapAssetRoundTripsThroughCompactFormat() {
        val asset = TravelMapAsset(
            aspectRatio = 1.3622f,
            cityId = "330100",
            cityName = "杭州市",
            provinceId = "330000",
            provinceName = "浙江省",
            subdivision = "town",
            regions = listOf(
                TravelRegionAsset(
                    id = "330102",
                    name = "上城区",
                    level = "county",
                    label = "上城",
                    labelX = 0.1234f,
                    labelY = 1.2047f,
                    interactive = false,
                    provinceId = "330000",
                    provinceName = "浙江省",
                    parentId = "330100",
                    parentName = "杭州市",
                    rings = listOf(
                        floatArrayOf(0.1f, 0.2f, 0.15f, 0.24f, 1.036f, 0.012f),
                        floatArrayOf(0.5f, 0.5f, 0.6f, 0.4f, 0.7f, 0.3f),
                    ),
                ),
            ),
        )

        val encoded = CompactAssetCodec.encodeMapAsset(asset)
        val decoded = CompactAssetCodec.decodeMapAsset(encoded)
        assertEquals(asset.aspectRatio, decoded.aspectRatio, 0.0001f)
        assertEquals(asset.cityId, decoded.cityId)
        assertEquals(asset.regions.size, decoded.regions.size)
        val region = decoded.regions.single()
        assertEquals("上城区", region.name)
        assertEquals("上城", region.label)
        assertEquals(0.1234f, region.labelX, 0.0001f)
        assertEquals(1.2047f, region.labelY, 0.0001f)
        assertFalse(region.interactive)
        assertEquals(2, region.rings.size)
        assertEquals(6, region.rings[0].size)
        assertEquals(0.1f, region.rings[0][0], 0.0001f)
        assertEquals(1.036f, region.rings[0][4], 0.0001f)
        assertEquals(0.012f, region.rings[0][5], 0.0001f)

        val fromJson = json.decodeFromString<TravelMapAsset>(
            CompactAssetCodec.decodeMapAssetJson(encoded),
        )
        assertEquals("上城区", fromJson.regions.single().name)
        assertEquals(6, fromJson.regions.single().rings.first().size)
    }

    @Test
    fun packedAssetsKeepAllAdministrativeData() {
        val china = decodeMap(File(dataDir, "china.json.tzc"))
        assertEquals(406, china.regions.size)
        assertEquals(34, china.regions.count { it.level == "province" })
        assertEquals(1.3622f, china.aspectRatio, 0.0001f)
        assertTrue(china.regions.any { it.id == "330000" && it.name == "浙江省" })
        assertTrue(china.regions.filter { it.level == "city" }.all { it.rings.isNotEmpty() })

        val province = decodeMap(File(dataDir, "provinces/330000.json.tzc"))
        assertEquals("330000", province.provinceId)
        assertTrue(province.regions.any { it.id == "330100" && it.name == "杭州市" })

        val city = decodeMap(File(dataDir, "cities/330100.json.tzc"))
        assertEquals("330100", city.cityId)
        assertTrue(city.regions.any { it.id == "330106" && it.name == "西湖区" })

        val index = json.decodeFromString<TravelRegionIndex>(
            CompactAssetCodec.gunzipToString(File(dataDir, "regions.json.gz").readBytes()),
        )
        assertEquals(1, index.effectiveVersion)
        assertTrue(index.updatedAt.isNotBlank())
        assertTrue(index.changes.isNotEmpty())
        assertEquals(3380, index.regions.size)
        assertEquals(34, index.regions.count { it[2] == "p" })
        assertEquals(363, index.regions.count { it[2] == "c" })
        assertEquals(2983, index.regions.count { it[2] == "d" })
        assertTrue(index.regions.any { it[0] == "330106" && it[1] == "西湖区" })

        val packedFiles = dataDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(CompactAssetCodec.MAP_ASSET_SUFFIX) }
            .toList()
        assertEquals(405, packedFiles.size)
        packedFiles.forEach { file ->
            val map = decodeMap(file)
            assertTrue("${file.name} 区域为空", map.regions.isNotEmpty())
            assertTrue("${file.name} 存在缺少 id 的区域", map.regions.all { it.id.isNotBlank() })
        }
        assertFalse(File(dataDir, "china.json").exists())
        assertFalse(File(dataDir, "regions.json").exists())
    }

    private fun decodeMap(file: File): TravelMapAsset {
        assertTrue("缺少资产 ${file.path}", file.isFile)
        return CompactAssetCodec.decodeMapAsset(file.readBytes())
    }
}
