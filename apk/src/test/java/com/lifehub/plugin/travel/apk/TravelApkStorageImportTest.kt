package com.lifehub.plugin.travel.apk

import com.lifehub.app.plugins.TravelPlugin
import com.lifehub.pluginapi.PluginApkProtocol
import com.lifehub.pluginapi.PluginDataSnapshot
import com.lifehub.pluginapi.PluginSnapshotCollection
import com.lifehub.pluginapi.PluginSnapshotRecord
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 旧版（v1/v2）备份导入时先迁移到当前 schema，再写入 SQLite。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TravelApkStorageImportTest {

    private val json = PluginApkProtocol.json

    @Test
    fun importsV2SnapshotAfterMigratingReviewsAndRatings() {
        val storage = TravelApkStorage(RuntimeEnvironment.getApplication())
        val snapshot = PluginDataSnapshot(
            pluginId = TravelPlugin.PLUGIN_ID,
            dataSchemaVersion = 2,
            collections = listOf(
                PluginSnapshotCollection(
                    collection = "travel_places",
                    records = listOf(
                        PluginSnapshotRecord(
                            id = "110000",
                            payload = """{"id":"110000","name":"北京","level":"province",""" +
                                """"note":"旧备注","lit":true,"visitedAt":0,"updatedAt":100}""",
                        ),
                    ),
                ),
                PluginSnapshotCollection(
                    collection = "travel_reviews",
                    records = listOf(
                        PluginSnapshotRecord(
                            id = "r1",
                            payload = """{"id":"r1","regionId":"110000","regionName":"北京",""" +
                                """"score":4,"text":"不错","createdAt":10,"updatedAt":20}""",
                        ),
                    ),
                ),
            ),
        )

        val count = storage.importSnapshot(json.encodeToString(snapshot))

        // 1 条地区 + 1 条评论 + 1 条由评分聚合出的地区评分。
        assertEquals(3, count)
        val reviews = storage.readAll("travel_reviews")
        assertEquals(1, reviews.size)
        assertEquals("r1", reviews.single().id)
        assertTrue(reviews.single().payload.contains("\"text\":\"不错\""))
        assertFalse(reviews.single().payload.contains("score"))
        val ratings = storage.readAll("travel_ratings")
        assertEquals(1, ratings.size)
        assertEquals("110000", ratings.single().id)
        assertTrue(ratings.single().payload.contains("\"rating\":4"))
        assertEquals(1, storage.readAll("travel_places").size)
    }

    @Test
    fun importsV1SnapshotAndTurnsLegacyNoteIntoComment() {
        val storage = TravelApkStorage(RuntimeEnvironment.getApplication())
        val snapshot = PluginDataSnapshot(
            pluginId = TravelPlugin.PLUGIN_ID,
            dataSchemaVersion = 1,
            collections = listOf(
                PluginSnapshotCollection(
                    collection = "travel_places",
                    records = listOf(
                        PluginSnapshotRecord(
                            id = "310000",
                            payload = """{"id":"310000","name":"上海","level":"province",""" +
                                """"note":"第一次来","updatedAt":100}""",
                        ),
                    ),
                ),
            ),
        )

        val count = storage.importSnapshot(json.encodeToString(snapshot))

        assertEquals(2, count)
        val reviews = storage.readAll("travel_reviews")
        assertEquals(1, reviews.size)
        assertEquals("legacy-310000", reviews.single().id)
        assertTrue(reviews.single().payload.contains("\"text\":\"第一次来\""))
        assertTrue(storage.readAll("travel_ratings").isEmpty())
        assertEquals(1, storage.readAll("travel_places").size)
    }

    @Test
    fun rejectsUnsupportedSchemaVersion() {
        val storage = TravelApkStorage(RuntimeEnvironment.getApplication())
        val snapshot = PluginDataSnapshot(
            pluginId = TravelPlugin.PLUGIN_ID,
            dataSchemaVersion = TravelApkStorage.DATA_SCHEMA_VERSION + 1,
            collections = emptyList(),
        )

        var error: Throwable? = null
        try {
            storage.importSnapshot(json.encodeToString(snapshot))
        } catch (e: IllegalArgumentException) {
            error = e
        }

        assertNotNull(error)
        assertTrue(error?.message?.contains("版本不兼容") == true)
    }
}
