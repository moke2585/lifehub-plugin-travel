package com.lifehub.app.plugins

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 地图等大型文本资产的紧凑存储编码。
 *
 * 原始 JSON 中坐标是十进制文本，直接压缩收益有限；这里把地图资产编码为
 * 「字符串表 + 万分位量化坐标 + 环内增量 varint」的二进制，再整体 gzip。
 * 坐标保留 4 位小数（与源数据精度一致），解码后按原有 JSON 结构返回，
 * 上层 [TravelPlugin] 的地图解析与测试路径无需变化。
 */
object CompactAssetCodec {

    const val MAP_ASSET_SUFFIX = ".tzc"
    const val TEXT_GZIP_SUFFIX = ".gz"

    private const val FORMAT_VERSION = 1
    private const val COORD_SCALE = 10_000f
    private val MAGIC = byteArrayOf('L'.code.toByte(), 'H'.code.toByte(), 'T'.code.toByte(), 'M'.code.toByte())
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    internal fun encodeMapAsset(asset: TravelMapAsset): ByteArray = gzip(encodeMapBinary(asset))

    internal fun decodeMapAsset(bytes: ByteArray): TravelMapAsset = decodeMapBinary(gunzip(bytes))

    /** 解码为与旧资产同构的 JSON 文本，供 provider 的 assetReader 透明返回。 */
    fun decodeMapAssetJson(bytes: ByteArray): String = json.encodeToString(decodeMapAsset(bytes))

    internal fun gzip(text: String): ByteArray = gzip(text.toByteArray(Charsets.UTF_8))

    internal fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }

    internal fun gunzip(bytes: ByteArray): ByteArray =
        GZIPInputStream(bytes.inputStream()).use { it.readBytes() }

    fun gunzipToString(bytes: ByteArray): String = gunzip(bytes).toString(Charsets.UTF_8)

    private fun encodeMapBinary(asset: TravelMapAsset): ByteArray {
        val table = StringTable()
        val body = ByteArrayOutputStream()
        body.writeVarint(table.indexOf(asset.cityId))
        body.writeVarint(table.indexOf(asset.cityName))
        body.writeVarint(table.indexOf(asset.provinceId))
        body.writeVarint(table.indexOf(asset.provinceName))
        body.writeVarint(table.indexOf(asset.subdivision))
        body.writeVarint(scale(asset.aspectRatio))
        body.writeVarint(asset.regions.size)
        asset.regions.forEach { region ->
            body.writeVarint(table.indexOf(region.id))
            body.writeVarint(table.indexOf(region.name))
            body.writeVarint(table.indexOf(region.level))
            body.writeVarint(table.indexOf(region.label))
            body.writeVarint(table.indexOf(region.provinceId))
            body.writeVarint(table.indexOf(region.provinceName))
            body.writeVarint(table.indexOf(region.parentId))
            body.writeVarint(table.indexOf(region.parentName))
            body.writeVarint(scale(region.labelX))
            body.writeVarint(scale(region.labelY))
            body.write(if (region.interactive) 1 else 0)
            body.writeVarint(region.rings.size)
            region.rings.forEach { ring ->
                val points = ring.size / 2
                body.writeVarint(points)
                var prevX = 0
                var prevY = 0
                for (index in 0 until points) {
                    val x = scale(ring[index * 2])
                    val y = scale(ring[index * 2 + 1])
                    if (index == 0) {
                        body.writeVarint(x)
                        body.writeVarint(y)
                    } else {
                        body.writeSignedVarint(x - prevX)
                        body.writeSignedVarint(y - prevY)
                    }
                    prevX = x
                    prevY = y
                }
            }
        }

        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write(FORMAT_VERSION)
        out.writeVarint(table.values.size)
        table.values.forEach { value ->
            val bytes = value.toByteArray(Charsets.UTF_8)
            out.writeVarint(bytes.size)
            out.write(bytes)
        }
        body.writeTo(out)
        return out.toByteArray()
    }

    private fun decodeMapBinary(binary: ByteArray): TravelMapAsset {
        val reader = BinaryReader(binary)
        val magic = reader.readBytes(MAGIC.size)
        require(magic.contentEquals(MAGIC)) { "紧凑地图资产格式标识不匹配" }
        val version = reader.readByte()
        require(version == FORMAT_VERSION) { "不支持的紧凑地图资产版本：$version" }
        val tableSize = reader.readVarint()
        require(tableSize in 0..100_000) { "字符串表过大：$tableSize" }
        val table = ArrayList<String>(tableSize)
        repeat(tableSize) {
            val length = reader.readVarint()
            require(length in 0..100_000) { "字符串长度不合法：$length" }
            table += reader.readBytes(length).toString(Charsets.UTF_8)
        }
        fun string(): String {
            val index = reader.readVarint()
            require(index in table.indices) { "字符串表索引越界：$index" }
            return table[index]
        }

        val cityId = string()
        val cityName = string()
        val provinceId = string()
        val provinceName = string()
        val subdivision = string()
        val aspectRatio = unscale(reader.readVarint())
        val regionCount = reader.readVarint()
        require(regionCount in 0..10_000) { "区域数量不合法：$regionCount" }
        val regions = ArrayList<TravelRegionAsset>(regionCount)
        repeat(regionCount) {
            val id = string()
            val name = string()
            val level = string()
            val label = string()
            val regionProvinceId = string()
            val regionProvinceName = string()
            val parentId = string()
            val parentName = string()
            val labelX = unscale(reader.readVarint())
            val labelY = unscale(reader.readVarint())
            val interactive = reader.readByte() != 0
            val ringCount = reader.readVarint()
            require(ringCount in 0..10_000) { "环数量不合法：$ringCount" }
            val rings = ArrayList<FloatArray>(ringCount)
            repeat(ringCount) {
                val points = reader.readVarint()
                require(points in 0..1_000_000) { "环点数不合法：$points" }
                val ring = FloatArray(points * 2)
                var prevX = 0
                var prevY = 0
                for (index in 0 until points) {
                    val x: Int
                    val y: Int
                    if (index == 0) {
                        x = reader.readVarint()
                        y = reader.readVarint()
                    } else {
                        x = prevX + reader.readSignedVarint()
                        y = prevY + reader.readSignedVarint()
                    }
                    ring[index * 2] = unscale(x)
                    ring[index * 2 + 1] = unscale(y)
                    prevX = x
                    prevY = y
                }
                rings += ring
            }
            regions += TravelRegionAsset(
                id = id,
                name = name,
                level = level,
                label = label,
                labelX = labelX,
                labelY = labelY,
                interactive = interactive,
                provinceId = regionProvinceId,
                provinceName = regionProvinceName,
                parentId = parentId,
                parentName = parentName,
                rings = rings,
            )
        }
        return TravelMapAsset(
            aspectRatio = aspectRatio,
            cityId = cityId,
            cityName = cityName,
            provinceId = provinceId,
            provinceName = provinceName,
            subdivision = subdivision,
            regions = regions,
        )
    }

    private fun scale(value: Float): Int {
        if (!value.isFinite()) return 0
        return (value * COORD_SCALE).toDouble().let { kotlin.math.round(it).toInt() }
    }

    private fun unscale(value: Int): Float = value / COORD_SCALE

    private class StringTable {
        private val indices = HashMap<String, Int>()
        val values = ArrayList<String>()

        fun indexOf(value: String): Int =
            indices.getOrPut(value) {
                values += value
                values.lastIndex
            }
    }

    private fun ByteArrayOutputStream.writeVarint(value: Int) {
        require(value >= 0) { "varint 不能为负数：$value" }
        var current = value
        while (true) {
            val byte = current and 0x7F
            current = current ushr 7
            if (current != 0) {
                write(byte or 0x80)
            } else {
                write(byte)
                break
            }
        }
    }

    private fun ByteArrayOutputStream.writeSignedVarint(value: Int) {
        writeVarint((value shl 1) xor (value shr 31))
    }

    private class BinaryReader(private val bytes: ByteArray) {
        private var position = 0

        fun readByte(): Int {
            require(position < bytes.size) { "紧凑地图资产数据截断" }
            return bytes[position++].toInt() and 0xFF
        }

        fun readBytes(count: Int): ByteArray {
            require(count >= 0 && position + count <= bytes.size) { "紧凑地图资产数据截断" }
            val result = bytes.copyOfRange(position, position + count)
            position += count
            return result
        }

        fun readVarint(): Int {
            var result = 0
            var shift = 0
            while (shift < 35) {
                val byte = readByte()
                result = result or ((byte and 0x7F) shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("varint 过长")
        }

        fun readSignedVarint(): Int {
            val value = readVarint()
            return (value ushr 1) xor -(value and 1)
        }
    }
}
