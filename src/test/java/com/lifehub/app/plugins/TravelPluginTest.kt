package com.lifehub.app.plugins

import com.lifehub.app.plugin.runtime.dataSourceKey
import com.lifehub.app.plugin.runtime.readAllRecords

import com.lifehub.app.plugins.testing.FakePluginStorage
import com.lifehub.pluginapi.PluginAction
import com.lifehub.pluginapi.PluginActionContext
import com.lifehub.pluginapi.PluginActionRequest
import com.lifehub.pluginapi.PluginActionResult
import com.lifehub.pluginapi.PluginDataResult
import com.lifehub.pluginapi.PluginPageDataContext
import com.lifehub.pluginapi.PluginPageDataRequest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelPluginTest {

    private val storage = FakePluginStorage()
    private val json = Json { ignoreUnknownKeys = true }

    private val chinaMap = """
        {
          "aspectRatio": 1.3,
          "regions": [
            {"id":"330000","name":"浙江省","level":"province","label":"浙江","labelX":0.5,"labelY":0.5,
             "interactive":false,"rings":[[0.0,0.0,1.0,0.0,1.0,1.0,0.0,0.5]]},
            {"id":"330100","name":"杭州市","level":"city","labelX":0.4,"labelY":0.4,
             "provinceId":"330000","provinceName":"浙江省",
             "rings":[[0.1,0.1,0.5,0.1,0.5,0.5,0.1,0.5]]},
            {"id":"330200","name":"宁波市","level":"city","labelX":0.7,"labelY":0.4,
             "provinceId":"330000","provinceName":"浙江省",
             "rings":[[0.55,0.1,0.9,0.1,0.9,0.5,0.55,0.5]]}
          ]
        }
    """.trimIndent()

    private val provinceMap = """
        {
          "aspectRatio": 1.2,
          "provinceId": "330000",
          "provinceName": "浙江省",
          "regions": [
            {"id":"330000","name":"浙江省","level":"province","interactive":false,
             "rings":[[0.0,0.0,1.0,0.0,1.0,1.0,0.0,1.0]]},
            {"id":"330100","name":"杭州市","level":"city","label":"杭州市","labelX":0.3,"labelY":0.3,
             "provinceId":"330000","provinceName":"浙江省",
             "rings":[[0.1,0.1,0.5,0.1,0.5,0.8,0.1,0.8]]},
            {"id":"330200","name":"宁波市","level":"city","label":"宁波市","labelX":0.7,"labelY":0.3,
             "provinceId":"330000","provinceName":"浙江省",
             "rings":[[0.55,0.1,0.9,0.1,0.9,0.8,0.55,0.8]]}
          ]
        }
    """.trimIndent()

    private val hangzhouMap = """
        {
          "aspectRatio": 1.2,
          "cityId": "330100",
          "cityName": "杭州市",
          "provinceId": "330000",
          "provinceName": "浙江省",
          "regions": [
            {"id":"330102","name":"上城区","level":"county","label":"上城区","labelX":0.3,"labelY":0.3,
             "rings":[[0.1,0.1,0.4,0.1,0.4,0.4,0.1,0.4]]},
            {"id":"330106","name":"西湖区","level":"county","label":"西湖区","labelX":0.7,"labelY":0.7,
             "rings":[[0.5,0.5,0.9,0.5,0.9,0.9,0.5,0.9]]}
          ]
        }
    """.trimIndent()

    private val ningboMap = """
        {
          "aspectRatio": 1.1,
          "cityId": "330200",
          "cityName": "宁波市",
          "provinceId": "330000",
          "provinceName": "浙江省",
          "regions": [
            {"id":"330203","name":"海曙区","level":"county","label":"海曙区","labelX":0.5,"labelY":0.5,
             "rings":[[0.2,0.2,0.8,0.2,0.8,0.8,0.2,0.8]]}
          ]
        }
    """.trimIndent()

    private val dongguanMap = """
        {
          "aspectRatio": 1.1,
          "cityId": "441900",
          "cityName": "东莞市",
          "provinceId": "440000",
          "provinceName": "广东省",
          "subdivision": "town",
          "regions": [
            {"id":"441900o1","name":"虎门镇","level":"county","label":"虎门","labelX":0.3,"labelY":0.3,
             "rings":[[0.1,0.1,0.4,0.1,0.4,0.4,0.1,0.4]]},
            {"id":"441900o2","name":"长安镇","level":"county","label":"长安","labelX":0.7,"labelY":0.7,
             "rings":[[0.5,0.5,0.9,0.5,0.9,0.9,0.5,0.9]]}
          ]
        }
    """.trimIndent()

    private val regionIndex = """
        {
          "regions": [
            ["330000","浙江省","p","330000","浙江省","",""],
            ["330100","杭州市","c","330000","浙江省","330100","杭州市"],
            ["330102","上城区","d","330000","浙江省","330100","杭州市"],
            ["330106","西湖区","d","330000","浙江省","330100","杭州市"],
            ["360000","江西省","p","360000","江西省","",""],
            ["360700","赣州市","c","360000","江西省","360700","赣州市"],
            ["360733","会昌县","d","360000","江西省","360700","赣州市"]
          ]
        }
    """.trimIndent()

    private var regionIndexAsset: String = regionIndex

    private val assets = mapOf(
        "data/china.json" to chinaMap,
        "data/provinces/330000.json" to provinceMap,
        "data/cities/330100.json" to hangzhouMap,
        "data/cities/330200.json" to ningboMap,
        "data/cities/441900.json" to dongguanMap,
    )

    private fun assetFor(path: String): String? =
        if (path == "data/regions.json") regionIndexAsset else assets[path]

    @Test
    fun ratingCommentAndLightAreIndependent() {
        // 未点亮也可以评分和评论。
        setRating("330106", 4)
        addComment("330106", "西湖区", "330100", "杭州市", "先写评论，还没点亮")
        var header = loadHeader("330106", "西湖区")
        assertTrue(header.periodLabel.contains("未点亮"))
        assertTrue(header.periodLabel.contains("评分 4.0"))
        assertTrue(header.periodLabel.contains("1 条评论"))

        var city = loadCityMap("330100", "杭州市")
        assertFalse(city.geo!!.subtitle.contains("平均评分"))
        assertFalse(city.geo!!.regions.single { it.id == "330106" }.lit)

        light("330106", "西湖区", "330100", "杭州市")
        city = loadCityMap("330100", "杭州市")
        assertTrue(city.geo!!.subtitle.contains("平均评分 4.0"))
        assertTrue(city.geo!!.regions.single { it.id == "330106" }.lit)
        assertTrue(city.geo!!.regions.single { it.id == "330106" }.label.contains("4.0"))
        assertEquals("4", city.geo!!.regions.single { it.id == "330106" }.params["rating"])

        header = loadHeader("330106", "西湖区")
        assertTrue(header.periodLabel.contains("已点亮"))
        assertTrue(header.periodLabel.contains("评分 4.0"))

        unlight("330106")
        header = loadHeader("330106", "西湖区")
        assertTrue(header.periodLabel.contains("未点亮"))
        assertTrue(header.periodLabel.contains("评分 4.0"))
        city = loadCityMap("330100", "杭州市")
        assertFalse(city.geo!!.subtitle.contains("平均评分"))
        assertEquals(1, load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106")).items.size)
    }

    @Test
    fun cityAndProvinceRatingsAggregateOnlyLitRatedChildren() {
        light("330106", "西湖区", "330100", "杭州市")
        setRating("330106", 5)
        light("330102", "上城区", "330100", "杭州市")
        setRating("330102", 3)
        light("330203", "海曙区", "330200", "宁波市")
        setRating("330203", 5)

        var province = loadProvinceMap()
        assertTrue(province.geo!!.subtitle.contains("平均评分 4.5"))
        assertEquals("杭州市 4.0", province.geo!!.regions.single { it.id == "330100" }.label)
        assertEquals("宁波市 5.0", province.geo!!.regions.single { it.id == "330200" }.label)

        var china = load(TravelPlugin.SOURCE_CHINA_MAP).geo!!
        assertTrue(china.regions.single { it.id == "330000" }.label.contains("4.5"))

        setRating("330102", 1)
        province = loadProvinceMap()
        assertTrue(province.geo!!.subtitle.contains("平均评分 4.0"))
        assertTrue(province.geo!!.regions.single { it.id == "330100" }.label.contains("3.0"))

        // 未点亮的下属区县即使有评分，也不计入城市均分。
        unlight("330102")
        province = loadProvinceMap()
        assertTrue(province.geo!!.subtitle.contains("平均评分 5.0"))
        assertTrue(province.geo!!.regions.single { it.id == "330100" }.label.contains("5.0"))

        china = load(TravelPlugin.SOURCE_CHINA_MAP).geo!!
        assertTrue(china.regions.single { it.id == "330000" }.label.contains("5.0"))
    }

    @Test
    fun multipleCommentsAreIndependentFromRatingAndCanBeDeleted() {
        setRating("330106", 5)
        addComment("330106", "西湖区", "330100", "杭州市", "第一条评论")
        addComment("330106", "西湖区", "330100", "杭州市", "第二条评论")

        val comments = load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106"))
        assertEquals(2, comments.items.size)
        val first = comments.items.first()
        assertTrue(first.title.contains("评论"))

        val deleted = deleteComment(first.id)
        assertTrue(deleted is PluginActionResult.Refresh)
        assertEquals(1, load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106")).items.size)

        // 删除评论不影响地区评分。
        val header = loadHeader("330106", "西湖区")
        assertTrue(header.periodLabel.contains("评分 5.0"))
        assertTrue(header.periodLabel.contains("1 条评论"))
    }

    @Test
    fun emptyCommentIsRejectedAndRatingMustBeOneToFive() {
        val empty = addComment("330106", "西湖区", "330100", "杭州市", "   ")
        assertTrue(empty is PluginActionResult.Failure)

        val badRating = setRating("330106", 0)
        assertTrue(badRating is PluginActionResult.Failure)
        val tooHigh = setRating("330106", 6)
        assertTrue(tooHigh is PluginActionResult.Failure)
    }

    @Test
    fun commentsListShowsRegionRating() {
        setRating("330106", 4)
        addComment("330106", "西湖区", "330100", "杭州市", "沿着湖边走了一圈")
        addComment("330106", "西湖区", "330100", "杭州市", "第二次来")

        val comments = load(TravelPlugin.SOURCE_REVIEWS)
        assertEquals(2, comments.items.size)
        assertTrue(comments.items.all { it.title.contains("浙江省 · 杭州市 · 西湖区") })
        assertTrue(comments.items.all { it.footer.contains("地区评分 4 星") })

        val search = load(TravelPlugin.SOURCE_SEARCH, mapOf("query" to "湖边"))
        assertEquals(1, search.items.size)
        assertTrue(search.items.single().footer.contains("地区评分 4 星"))

        val noRating = load(TravelPlugin.SOURCE_SEARCH, mapOf("query" to "宁波"))
        assertTrue(noRating.items.isEmpty())
    }

    @Test
    fun migrationV1NoteBecomesCommentWithoutRating() {
        val legacy = LegacyTravelPlace(
            id = "330106",
            name = "西湖区",
            cityId = "330100",
            cityName = "杭州市",
            provinceId = "330000",
            provinceName = "浙江省",
            note = "旧版备注",
            lit = true,
            visitedAt = 100L,
            updatedAt = 200L,
        )
        storage.insert("travel_places", json.encodeToString(legacy), legacy.id)

        TravelPlugin.migration.migrate(storage, 1, 3)

        val record = storage.get("travel_reviews", "legacy-330106")
        assertNotNull(record)
        val comment = json.decodeFromString<TravelReview>(record!!.payload)
        assertEquals("旧版备注", comment.text)
        assertTrue(storage.get("travel_ratings", "330106") == null)
        assertTrue(loadHeader("330106", "西湖区").periodLabel.contains("未评分"))

        TravelPlugin.migration.migrate(storage, 1, 3)
        assertEquals(1, storage.count("travel_reviews"))
    }

    @Test
    fun migrationV2ScoresBecomeOneRegionRating() {
        val v2a = LegacyTravelReview(
            id = "r1",
            regionId = "330106",
            regionName = "西湖区",
            cityId = "330100",
            cityName = "杭州市",
            provinceId = "330000",
            provinceName = "浙江省",
            score = 4,
            text = "第一次",
            createdAt = 1L,
            updatedAt = 1L,
        )
        val v2b = v2a.copy(id = "r2", score = 3, text = "第二次", createdAt = 2L, updatedAt = 2L)
        storage.insert("travel_reviews", json.encodeToString(v2a), v2a.id)
        storage.insert("travel_reviews", json.encodeToString(v2b), v2b.id)

        TravelPlugin.migration.migrate(storage, 2, 3)

        val rating = storage.get("travel_ratings", "330106")
        assertNotNull(rating)
        assertEquals(4, json.decodeFromString<TravelRating>(rating!!.payload).rating)
        assertEquals(2, storage.count("travel_reviews"))
        val rewritten = json.decodeFromString<TravelReview>(
            storage.get("travel_reviews", "r1")!!.payload,
        )
        assertEquals("第一次", rewritten.text)

        // 重复执行不会覆盖已有评分或重复评论。
        TravelPlugin.migration.migrate(storage, 2, 3)
        assertEquals(1, storage.count("travel_ratings"))
        assertEquals(2, storage.count("travel_reviews"))
    }

    @Test
    fun rankingAndLevelOneRemindersUseRatedPlacesOnly() {
        light("330203", "海曙区", "330200", "宁波市")
        setRating("330203", 5)
        // 杭州只点亮、不评分：应出现在提醒中，但不进入任何榜单。
        light("330102", "上城区", "330100", "杭州市")

        val overview = load(TravelPlugin.SOURCE_RANK_OVERVIEW)
        assertEquals("1", overview.metrics[0].value)
        assertEquals("1", overview.metrics[1].value)
        assertEquals("1", overview.metrics[2].value)
        assertEquals("1", overview.metrics[3].value)
        assertTrue(overview.periodLabel.contains("还有 1 个"))

        val provinces = load(TravelPlugin.SOURCE_RANK_PROVINCES)
        assertEquals(1, provinces.items.size)
        assertEquals("浙江", provinces.items.single().title)
        assertEquals("5.0", provinces.items.single().trailing)

        val cities = load(TravelPlugin.SOURCE_RANK_CITIES)
        assertEquals(1, cities.items.size)
        assertEquals("宁波市", cities.items.single().title)
        assertEquals("5.0", cities.items.single().trailing)

        val counties = load(TravelPlugin.SOURCE_RANK_COUNTIES)
        assertEquals(1, counties.items.size)
        assertEquals("海曙区", counties.items.single().title)

        val china = load(TravelPlugin.SOURCE_CHINA_MAP).geo!!
        assertTrue(china.regions.single { it.id == "330100" }.label.isEmpty())
        assertTrue(china.regions.single { it.id == "330200" }.label.isEmpty())
        assertTrue(china.regions.single { it.id == "330000" }.label.contains("5.0"))
        assertFalse(china.subtitle.contains("平均评分"))
        assertTrue(china.subtitle.contains("1 个城市待评分"))

        val province = loadProvinceMap().geo!!
        assertTrue(province.subtitle.contains("1 个市待评分"))
        val city = loadCityMap("330100", "杭州市").geo!!
        assertTrue(city.subtitle.contains("1 个区县待评分"))

        val summary = load(TravelPlugin.SOURCE_SUMMARY)
        assertEquals(3, summary.metrics.size)
        assertTrue(summary.metrics.none { it.label == "平均评分" })
    }

    @Test
    fun townLevelCityUsesStreetAndTownWording() {
        light("441900o1", "虎门镇", "441900", "东莞市")
        val city = loadCityMap("441900", "东莞市").geo!!
        assertTrue(city.subtitle.contains("已点亮 1/2 个街道/镇"))
        assertFalse(city.subtitle.contains("个区县"))
        assertTrue(city.regions.single { it.id == "441900o1" }.lit)
        assertTrue(city.regions.single { it.id == "441900o1" }.label.contains("虎门"))
    }

    @Test
    fun provinceAndCityMapsRejectInvalidIds() {
        val province = load(
            TravelPlugin.SOURCE_PROVINCE_MAP,
            mapOf("provinceId" to "../china"),
        )
        assertTrue(province.isError)

        val city = load(
            TravelPlugin.SOURCE_CITY_MAP,
            mapOf("cityId" to "../china"),
        )
        assertTrue(city.isError)
    }

    @Test
    fun regionSearchFindsPlacesAndLightsFromResult() {
        val first = load(
            TravelPlugin.SOURCE_REGION_SEARCH,
            mapOf("query" to "上城"),
        )
        assertEquals(1, first.items.size)
        val item = first.items.single()
        assertEquals("上城区", item.title)
        assertTrue(item.subtitle.contains("未点亮"))
        assertEquals(2, item.actions.size)
        assertEquals("点亮", item.actions.first().label)

        val host = item.actions.first().action as PluginAction.Host
        val lit = action(host.actionId, host.params)
        assertTrue(lit is PluginActionResult.Refresh)

        val after = load(
            TravelPlugin.SOURCE_REGION_SEARCH,
            mapOf("query" to "上城"),
        )
        val litItem = after.items.single()
        assertTrue(litItem.subtitle.contains("已点亮"))
        assertEquals("取消点亮", litItem.actions.first().label)
    }

    @Test
    fun regionSearchActionRequiresQueryAndNavigates() {
        val blank = action(TravelPlugin.ACTION_SEARCH_REGIONS, emptyMap())
        assertTrue(blank is PluginActionResult.ShowMessage)
        val nav = action(
            TravelPlugin.ACTION_SEARCH_REGIONS,
            mapOf("query" to "会昌"),
        )
        assertTrue(nav is PluginActionResult.Navigate)
        assertEquals(
            TravelPlugin.PAGE_SEARCH_REGION,
            (nav as PluginActionResult.Navigate).pageId,
        )
        assertEquals("会昌", nav.params["query"])
    }

    @Test
    fun reviewSearchFilterAndPagination() {
        light("330106", "西湖区", "330100", "杭州市")
        setRating("330106", 5)
        light("330102", "上城区", "330100", "杭州市")
        setRating("330102", 4)
        light("360733", "会昌县", "360700", "赣州市")
        setRating("360733", 2)
        addCommentWithParams(
            "330106", "西湖区", "330100", "杭州市", "330000", "浙江省",
            "沿着湖边散步，适合慢走", "美食,亲子",
        )
        addCommentWithParams(
            "330102", "上城区", "330100", "杭州市", "330000", "浙江省",
            "老街小吃很多", "美食",
        )
        addCommentWithParams(
            "360733", "会昌县", "360700", "赣州市", "360000", "江西省",
            "丹霞风景很好", "自然",
        )

        assertEquals(3, load(TravelPlugin.SOURCE_REVIEWS).items.size)
        assertEquals(3, load(TravelPlugin.SOURCE_REVIEWS, mapOf("rating" to "all")).items.size)

        val byContent = load(TravelPlugin.SOURCE_REVIEWS, mapOf("query" to "湖边"))
        assertEquals(1, byContent.items.size)
        assertTrue(byContent.items.single().title.contains("西湖区"))
        val byTag = load(TravelPlugin.SOURCE_REVIEWS, mapOf("query" to "美食"))
        assertEquals(2, byTag.items.size)
        assertTrue(
            storage.readAllRecords("travel_reviews")
                .any { it.payload.contains("\"tags\":[\"美食\",\"亲子\"]") },
        )

        assertEquals(1, load(TravelPlugin.SOURCE_REVIEWS, mapOf("rating" to "5")).items.size)
        assertEquals(1, load(TravelPlugin.SOURCE_REVIEWS, mapOf("rating" to "4")).items.size)
        val low = load(TravelPlugin.SOURCE_REVIEWS, mapOf("rating" to "low"))
        assertEquals(1, low.items.size)
        assertTrue(low.items.single().title.contains("会昌县"))

        assertEquals(1, load(TravelPlugin.SOURCE_REVIEWS, mapOf("province" to "江西")).items.size)
        assertEquals(2, load(TravelPlugin.SOURCE_REVIEWS, mapOf("province" to "330000")).items.size)

        val combined = load(
            TravelPlugin.SOURCE_REVIEWS,
            mapOf("query" to "美食", "province" to "浙江", "rating" to "4"),
        )
        assertEquals(1, combined.items.size)
        assertTrue(combined.items.single().title.contains("上城区"))

        val page1 = load(TravelPlugin.SOURCE_REVIEWS, mapOf("limit" to "2"), offset = 0)
        val page2 = load(TravelPlugin.SOURCE_REVIEWS, mapOf("limit" to "2"), offset = 2)
        assertEquals(2, page1.items.size)
        assertEquals(1, page2.items.size)
        val ids1 = page1.items.map { it.id }.toSet()
        assertTrue(page2.items.none { it.id in ids1 })
        val filteredPage = load(
            TravelPlugin.SOURCE_REVIEWS,
            mapOf("query" to "美食", "limit" to "1"),
            offset = 1,
        )
        assertEquals(1, filteredPage.items.size)

        val filteredNav = action(
            TravelPlugin.ACTION_FILTER_REVIEWS,
            mapOf("query" to "美食", "province" to "浙江", "rating" to "4"),
        ) as PluginActionResult.Navigate
        assertEquals(TravelPlugin.PAGE_REVIEWS, filteredNav.pageId)
        assertEquals(
            mapOf("query" to "美食", "province" to "浙江", "rating" to "4"),
            filteredNav.params,
        )
        assertEquals(1, load(TravelPlugin.SOURCE_REVIEWS, filteredNav.params).items.size)
        val resetNav = action(TravelPlugin.ACTION_RESET_REVIEWS, emptyMap()) as PluginActionResult.Navigate
        assertEquals(TravelPlugin.PAGE_REVIEWS, resetNav.pageId)
        assertTrue(resetNav.params.isEmpty())
        val more = action(TravelPlugin.ACTION_LOAD_MORE_REVIEWS, emptyMap()) as PluginActionResult.Refresh
        assertTrue(more.append)
        assertEquals(listOf(TravelPlugin.SOURCE_REVIEWS), more.sourceIds)
    }

    @Test
    fun placeHeaderDynamicActionClearRatingUndoAndTagDisplayWork() {
        // 未点亮时主操作为“点亮这里”
        var header = loadHeader("330106", "西湖区")
        assertEquals("点亮这里", header.primaryAction?.label)
        assertEquals("0", header.fieldValues["rating"])

        // 点亮后切换为次级“已点亮 · 点击取消点亮”
        light("330106", "西湖区", "330100", "杭州市")
        header = loadHeader("330106", "西湖区")
        assertEquals("已点亮 · 点击取消点亮", header.primaryAction?.label)

        // 取消点亮带撤销动作，执行撤销后重新点亮
        val unlit = unlight("330106") as PluginActionResult.Refresh
        assertEquals("撤销", unlit.undoLabel)
        val undoLight = unlit.undoAction as PluginAction.Host
        assertTrue(action(undoLight.actionId, undoLight.params) is PluginActionResult.Refresh)
        assertTrue(loadHeader("330106", "西湖区").periodLabel.contains("已点亮"))

        // 评分后可清除，清除评分支持撤销，且回填 rating 字段值
        setRating("330106", 5)
        assertEquals("5", loadHeader("330106", "西湖区").fieldValues["rating"])
        val cleared = action(TravelPlugin.ACTION_CLEAR_RATING, mapOf("regionId" to "330106"))
            as PluginActionResult.Refresh
        assertEquals("0", loadHeader("330106", "西湖区").fieldValues["rating"])
        val undoRating = cleared.undoAction as PluginAction.Host
        assertTrue(action(undoRating.actionId, undoRating.params) is PluginActionResult.Refresh)
        assertEquals("5", loadHeader("330106", "西湖区").fieldValues["rating"])

        // 带标签发评论：同时清空 comment 与 tags，并在地区页与总评论页展示 #标签
        val added = addCommentWithParams(
            "330106", "西湖区", "330100", "杭州市", "330000", "浙江省",
            "苏堤春晓太美了", "风景,美食",
        ) as PluginActionResult.Refresh
        assertEquals(listOf("comment", "tags"), added.clearInputIds)
        val placeComments = load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106"))
        assertTrue(placeComments.items.single().subtitle.contains("#风景 #美食"))
        val allComments = load(TravelPlugin.SOURCE_REVIEWS)
        assertTrue(allComments.items.single().footer.contains("#风景 #美食"))

        // 删除评论支持撤销恢复（保留原内容与标签）
        val deleted = deleteComment(placeComments.items.single().id) as PluginActionResult.Refresh
        assertEquals("撤销", deleted.undoLabel)
        assertTrue(load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106")).items.isEmpty())
        val undoDelete = deleted.undoAction as PluginAction.Host
        assertTrue(action(undoDelete.actionId, undoDelete.params) is PluginActionResult.Refresh)
        val restored = load(TravelPlugin.SOURCE_PLACE_REVIEWS, mapOf("regionId" to "330106"))
        assertEquals(1, restored.items.size)
        assertTrue(restored.items.single().subtitle.contains("#风景 #美食"))
    }

    @Test
    fun provinceCitiesCityPlacesUnratedTabAndMultiTokenSearchWork() {
        light("330106", "西湖区", "330100", "杭州市")
        setRating("330106", 5)
        light("330102", "上城区", "330100", "杭州市")

        // 省页城市列表：已点亮的杭州排在未点亮的宁波前
        val provinceCities = load(
            TravelPlugin.SOURCE_PROVINCE_CITIES,
            mapOf("provinceId" to "330000", "provinceName" to "浙江省"),
        )
        assertEquals(2, provinceCities.items.size)
        assertEquals("杭州市", provinceCities.items[0].title)
        assertEquals("已点亮城市", provinceCities.items[0].groupTitle)
        assertEquals("5.0★", provinceCities.items[0].trailing)
        assertEquals("宁波市", provinceCities.items[1].title)

        // 市页区县列表：支持列表内一键点亮/取消点亮
        val cityPlaces = load(
            TravelPlugin.SOURCE_CITY_PLACES,
            mapOf("cityId" to "330100", "cityName" to "杭州市", "provinceId" to "330000"),
        )
        assertEquals(2, cityPlaces.items.size)
        assertEquals("西湖区", cityPlaces.items[0].title)
        assertEquals("取消点亮", cityPlaces.items[0].actions.single().label)

        // 评分榜“待评分”标签页列出已点亮但未评分的上城区
        val unrated = load(TravelPlugin.SOURCE_RANK_UNRATED)
        assertEquals(1, unrated.items.size)
        assertEquals("上城区", unrated.items.single().title)
        assertEquals("去评分", unrated.items.single().trailing)

        // 搜索支持“省 + 区”空格组合关键词
        val combo = load(TravelPlugin.SOURCE_REGION_SEARCH, mapOf("query" to "浙江 西湖"))
        assertEquals(1, combo.items.size)
        assertEquals("西湖区", combo.items.single().title)
    }

    @Test
    fun regionDataUpdatePreservesUserDataAlignsByCodeAndIsIdempotent() {
        light("330106", "西湖区", "330100", "杭州市")
        setRating("330106", 5)
        addCommentWithParams(
            "330106", "西湖区", "330100", "杭州市", "330000", "浙江省",
            "旧评论内容", "旧标签",
        )
        light("330102", "上城区", "330100", "杭州市")
        setRating("330102", 4)
        addCommentWithParams(
            "330102", "上城区", "330100", "杭州市", "330000", "浙江省",
            "老城评论", "",
        )
        storage.insert(
            "travel_plugin_state",
            json.encodeToString(
                RegionDataState(
                    dataVersion = 1,
                    updatedAt = "2026-12-20",
                    appliedAt = 10L,
                    regionCount = 7,
                ),
            ),
            "region_data_version",
        )
        regionIndexAsset = versionedIndex(
            dataVersion = 2,
            updatedAt = "2027-01-01",
            changes = listOf("新增临平区", "上城区名称调整"),
            extraRegions = ",\n            [\"330113\",\"临平区\",\"d\",\"330000\",\"浙江省\",\"330100\",\"杭州市\"]",
            shangchengName = "上城区（新）",
        )

        // 搜索时自动触发版本合并，新增地区立即出现在索引结果中。
        val searchNew = load(TravelPlugin.SOURCE_REGION_SEARCH, mapOf("query" to "临平"))
        assertEquals(1, searchNew.items.size)
        assertEquals("临平区", searchNew.items.single().title)
        val searchUpdated = load(TravelPlugin.SOURCE_REGION_SEARCH, mapOf("query" to "上城"))
        assertEquals("上城区（新）", searchUpdated.items.single().title)

        val stateRecord = storage.get("travel_plugin_state", "region_data_version")
        assertNotNull(stateRecord)
        val state = json.decodeFromString<RegionDataState>(stateRecord!!.payload)
        assertEquals(2, state.dataVersion)
        assertEquals("2027-01-01", state.updatedAt)
        assertEquals(8, state.regionCount)
        assertTrue(state.appliedAt > 10L)

        // 点亮、评分、评论内容保留；评论地区名按 code 对齐到新版本。
        val place = json.decodeFromString<TravelPlace>(storage.get("travel_places", "330106")!!.payload)
        assertTrue(place.lit)
        assertEquals("西湖区", place.name)
        assertEquals(
            5,
            json.decodeFromString<TravelRating>(storage.get("travel_ratings", "330106")!!.payload).rating,
        )
        val reviews = storage.readAllRecords("travel_reviews")
            .map { json.decodeFromString<TravelReview>(it.payload) }
        val comment106 = reviews.single { it.regionId == "330106" }
        assertEquals("旧评论内容", comment106.text)
        assertEquals(listOf("旧标签"), comment106.tags)
        val comment102 = reviews.single { it.regionId == "330102" }
        assertEquals("老城评论", comment102.text)
        assertEquals("上城区（新）", comment102.regionName)
        assertEquals("上城区（新）", placeName(storage, "330102"))

        // 重复应用幂等：不再调整记录，也不改写应用时间。
        val index = json.decodeFromString<TravelRegionIndex>(regionIndexAsset)
        val again = TravelPlugin.ensureRegionDataUpToDate(storage, index, now = 999L)
        assertFalse(again.updated)
        assertEquals(0, again.adjustedPlaces)
        assertEquals(0, again.adjustedReviews)
        val stateAfter = json.decodeFromString<RegionDataState>(
            storage.get("travel_plugin_state", "region_data_version")!!.payload,
        )
        assertEquals(state.appliedAt, stateAfter.appliedAt)
        assertEquals(2, storage.count("travel_places"))
        assertEquals(2, storage.count("travel_reviews"))
        assertEquals(2, storage.count("travel_ratings"))
    }

    @Test
    fun legacyDataWithoutRegionVersionDefaultsToFirstVersionAndAppliesOnce() {
        light("330106", "西湖区", "330100", "杭州市")
        setRating("330106", 4)
        addCommentWithParams(
            "330106", "西湖区", "330100", "杭州市", "330000", "浙江省",
            "旧数据评论", "",
        )
        assertTrue(storage.get("travel_plugin_state", "region_data_version") == null)

        // 旧索引没有 dataVersion 字段，按默认首版（1）处理并自动应用一次。
        assertTrue(TravelPlugin.syncRegionData(storage, { path -> assetFor(path) }, now = 100L))
        val state = json.decodeFromString<RegionDataState>(
            storage.get("travel_plugin_state", "region_data_version")!!.payload,
        )
        assertEquals(1, state.dataVersion)
        assertEquals(100L, state.appliedAt)
        assertTrue(json.decodeFromString<TravelPlace>(storage.get("travel_places", "330106")!!.payload).lit)
        assertEquals(
            4,
            json.decodeFromString<TravelRating>(storage.get("travel_ratings", "330106")!!.payload).rating,
        )
        assertEquals(1, storage.count("travel_reviews"))

        assertFalse(TravelPlugin.syncRegionData(storage, { path -> assetFor(path) }, now = 200L))
        val stateAgain = json.decodeFromString<RegionDataState>(
            storage.get("travel_plugin_state", "region_data_version")!!.payload,
        )
        assertEquals(100L, stateAgain.appliedAt)
    }

    @Test
    fun dataVersionActionsAndDataSourcesExposeVersionInfo() {
        storage.insert(
            "travel_plugin_state",
            json.encodeToString(
                RegionDataState(
                    dataVersion = 1,
                    updatedAt = "2026-12-20",
                    appliedAt = 5L,
                    regionCount = 7,
                ),
            ),
            "region_data_version",
        )
        regionIndexAsset = versionedIndex(
            dataVersion = 2,
            updatedAt = "2027-01-01",
            changes = listOf("新增临平区", "上城区名称调整"),
        )

        val check = action(TravelPlugin.ACTION_CHECK_DATA_UPDATE, emptyMap())
        assertTrue(check is PluginActionResult.ShowMessage)
        assertTrue((check as PluginActionResult.ShowMessage).message.contains("发现新数据版本 v2"))

        val applied = action(TravelPlugin.ACTION_APPLY_DATA_UPDATE, emptyMap())
        assertTrue(applied is PluginActionResult.Refresh)
        assertTrue((applied as PluginActionResult.Refresh).message.orEmpty().contains("已应用数据版本 v2"))

        val again = action(TravelPlugin.ACTION_APPLY_DATA_UPDATE, emptyMap())
        assertTrue(again is PluginActionResult.Refresh)
        assertTrue((again as PluginActionResult.Refresh).message.orEmpty().contains("最新数据版本 v2"))

        val version = load(TravelPlugin.SOURCE_DATA_VERSION)
        assertEquals(4, version.metrics.size)
        assertEquals("v2", version.metrics.single { it.label == "内置数据版本" }.value)
        assertEquals("v2", version.metrics.single { it.label == "本地已应用版本" }.value)
        assertTrue(version.periodLabel.contains("最新"))
        val changes = load(TravelPlugin.SOURCE_DATA_CHANGES)
        assertTrue(changes.items.any { it.title == "新增临平区" })
        assertTrue(changes.items.any { it.title.contains("本地已应用数据版本 v2") })
    }

    private fun placeName(storage: FakePluginStorage, regionId: String): String? =
        storage.get("travel_places", regionId)?.let {
            json.decodeFromString<TravelPlace>(it.payload).name
        }

    private fun versionedIndex(
        dataVersion: Int,
        updatedAt: String = "2027-01-01",
        changes: List<String> = listOf("测试数据版本 $dataVersion"),
        extraRegions: String = "",
        shangchengName: String = "上城区",
    ): String = """
        {
          "dataVersion": $dataVersion,
          "updatedAt": "$updatedAt",
          "changes": ${json.encodeToString(changes)},
          "regions": [
            ["330000","浙江省","p","330000","浙江省","",""],
            ["330100","杭州市","c","330000","浙江省","330100","杭州市"],
            ["330102","$shangchengName","d","330000","浙江省","330100","杭州市"],
            ["330106","西湖区","d","330000","浙江省","330100","杭州市"],
            ["360000","江西省","p","360000","江西省","",""],
            ["360700","赣州市","c","360000","江西省","360700","赣州市"],
            ["360733","会昌县","d","360000","江西省","360700","赣州市"]
            $extraRegions
          ]
        }
    """.trimIndent()

    private fun addCommentWithParams(
        regionId: String,
        regionName: String,
        cityId: String,
        cityName: String,
        provinceId: String,
        provinceName: String,
        text: String,
        tags: String,
    ): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_ADD_COMMENT,
        params = buildMap {
            put("regionId", regionId)
            put("regionName", regionName)
            put("level", "county")
            put("cityId", cityId)
            put("cityName", cityName)
            put("provinceId", provinceId)
            put("provinceName", provinceName)
            put("comment", text)
            put("tags", tags)
        },
    )

    private fun light(
        regionId: String,
        regionName: String,
        cityId: String,
        cityName: String,
    ): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_LIGHT,
        params = regionParams(regionId, regionName, cityId, cityName),
    )

    private fun unlight(regionId: String): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_UNLIGHT,
        params = mapOf("regionId" to regionId),
    )

    private fun setRating(regionId: String, rating: Int): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_SET_RATING,
        params = mapOf("regionId" to regionId, "rating" to rating.toString()),
    )

    private fun addComment(
        regionId: String,
        regionName: String,
        cityId: String,
        cityName: String,
        text: String,
    ): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_ADD_COMMENT,
        params = regionParams(regionId, regionName, cityId, cityName) +
            mapOf("comment" to text),
    )

    private fun deleteComment(id: String): PluginActionResult = action(
        actionId = TravelPlugin.ACTION_DELETE_COMMENT,
        params = mapOf("id" to id),
    )

    private fun regionParams(
        regionId: String,
        regionName: String,
        cityId: String,
        cityName: String,
    ): Map<String, String> = mapOf(
        "regionId" to regionId,
        "regionName" to regionName,
        "level" to "county",
        "cityId" to cityId,
        "cityName" to cityName,
        "provinceId" to "330000",
        "provinceName" to "浙江省",
    )

    private fun action(actionId: String, params: Map<String, String>): PluginActionResult {
        val handler = TravelPlugin.actionHandlers.getValue(actionId)
        return handler.handle(
            PluginActionContext(
                request = PluginActionRequest(
                    pluginId = TravelPlugin.PLUGIN_ID,
                    pageId = "test",
                    actionId = actionId,
                    params = params,
                ),
                storage = storage,
                assetReader = { path -> assetFor(path) },
            ),
        )
    }

    private fun loadHeader(regionId: String, regionName: String): PluginDataResult = load(
        TravelPlugin.SOURCE_PLACE_HEADER,
        mapOf(
            "regionId" to regionId,
            "regionName" to regionName,
            "cityName" to "杭州市",
            "provinceName" to "浙江省",
        ),
    )

    private fun loadProvinceMap(): PluginDataResult = load(
        TravelPlugin.SOURCE_PROVINCE_MAP,
        mapOf("provinceId" to "330000", "provinceName" to "浙江省"),
    )

    private fun loadCityMap(cityId: String, cityName: String): PluginDataResult = load(
        TravelPlugin.SOURCE_CITY_MAP,
        mapOf(
            "cityId" to cityId,
            "cityName" to cityName,
            "provinceId" to "330000",
            "provinceName" to "浙江省",
        ),
    )

    private fun load(
        sourceId: String,
        params: Map<String, String> = emptyMap(),
        offset: Int = 0,
    ): PluginDataResult {
        val handler = TravelPlugin.dataHandlers.getValue(
            dataSourceKey(TravelPlugin.PLUGIN_ID, sourceId),
        )
        return handler.load(
            PluginPageDataContext(
                request = PluginPageDataRequest(
                    pluginId = TravelPlugin.PLUGIN_ID,
                    pageId = "test",
                    sourceId = sourceId,
                    params = params,
                    offset = offset,
                ),
                storage = storage,
                assetReader = { path -> assetFor(path) },
            ),
        )
    }
}
