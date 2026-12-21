package com.lifehub.plugin.travel.apk

import android.graphics.BitmapFactory
import com.lifehub.app.plugins.TravelPlugin
import com.lifehub.pluginapi.PluginActionContext
import com.lifehub.pluginapi.PluginActionRequest
import com.lifehub.pluginapi.PluginActionResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 足迹总结海报 PNG 生成与导出动作。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FootprintPosterTest {

    private val regionIndex = """
        {
          "dataVersion": 1,
          "updatedAt": "2026-12-20",
          "changes": ["初始版本"],
          "regions": [
            ["330000","浙江省","p","330000","浙江省","",""],
            ["330100","杭州市","c","330000","浙江省","330100","杭州市"],
            ["330106","西湖区","d","330000","浙江省","330100","杭州市"]
          ]
        }
    """.trimIndent()

    @Test
    fun rendersFootprintPosterPngAndExportsThroughAction() {
        val storage = TravelApkStorage(RuntimeEnvironment.getApplication())
        storage.insert(
            "travel_places",
            """{"id":"330106","name":"西湖区","level":"county","cityId":"330100",""" +
                """"cityName":"杭州市","provinceId":"330000","provinceName":"浙江省",""" +
                """"lit":true,"visitedAt":100,"updatedAt":100}""",
            "330106",
        )
        storage.insert(
            "travel_ratings",
            """{"regionId":"330106","rating":5,"updatedAt":100}""",
            "330106",
        )
        storage.insert(
            "travel_reviews",
            """{"id":"r1","regionId":"330106","regionName":"西湖区","level":"county",""" +
                """"cityId":"330100","cityName":"杭州市","provinceId":"330000",""" +
                """"provinceName":"浙江省","text":"湖光山色","tags":["亲子"],"""" +
                """"createdAt":100,"updatedAt":100}""",
            "r1",
        )
        val reader: (String) -> String? = { path ->
            if (path == "data/regions.json") regionIndex else null
        }

        val png = TravelPlugin.buildFootprintPng(storage, reader, LocalDate.of(2026, 12, 20))
        assertTrue(png.size > 1_000)
        assertEquals(0x89.toByte(), png[0])
        assertEquals('P'.code.toByte(), png[1])
        assertEquals('N'.code.toByte(), png[2])
        assertEquals('G'.code.toByte(), png[3])

        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
        assertNotNull(bitmap)
        assertEquals(1080, bitmap.width)
        assertEquals(1440, bitmap.height)

        val handler = TravelPlugin.actionHandlers.getValue(TravelPlugin.ACTION_SHARE_FOOTPRINT)
        val result = handler.handle(
            PluginActionContext(
                request = PluginActionRequest(
                    pluginId = TravelPlugin.PLUGIN_ID,
                    pageId = "map",
                    actionId = TravelPlugin.ACTION_SHARE_FOOTPRINT,
                ),
                storage = storage,
                assetReader = reader,
            ),
        )
        assertTrue(result is PluginActionResult.ExportImage)
        val export = result as PluginActionResult.ExportImage
        assertTrue(export.fileName.endsWith(".png"))
        assertTrue(export.pngBytes.size > 1_000)
    }
}
