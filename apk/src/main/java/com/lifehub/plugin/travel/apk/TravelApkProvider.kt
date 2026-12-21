package com.lifehub.plugin.travel.apk

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.lifehub.app.plugin.runtime.apk.ApkTransferStore
import com.lifehub.app.plugins.CompactAssetCodec
import com.lifehub.app.plugins.TravelPlugin
import com.lifehub.pluginapi.HostShareFileRequest
import com.lifehub.pluginapi.PluginActionContext
import com.lifehub.pluginapi.PluginActionRequest
import com.lifehub.pluginapi.PluginActionResult
import com.lifehub.pluginapi.PluginApkProtocol
import com.lifehub.pluginapi.PluginHostProtocol
import com.lifehub.pluginapi.PluginPageDataContext
import com.lifehub.pluginapi.PluginPageDataRequest
import com.lifehub.pluginapi.PluginPathRules
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/**
 * 旅迹 APK 插件的 Binder 入口。
 *
 * 宿主只通过 JSON 调用 provider；页面仍由宿主渲染，插件不包含 Compose。
 * 全国地图与导出图片等大响应通过 [ApkTransferStore] 分片传输。
 */
class TravelApkProvider : ContentProvider() {

    private lateinit var storage: TravelApkStorage
    private lateinit var transferStore: ApkTransferStore
    private val json = PluginApkProtocol.json

    override fun onCreate(): Boolean {
        val appContext = requireNotNull(context)
        storage = TravelApkStorage(appContext)
        transferStore = ApkTransferStore(File(appContext.cacheDir, TRANSFER_DIR))
        // 内置行政区划数据版本高于本地记录版本时，启动即自动合并。
        runCatching {
            TravelPlugin.syncRegionData(
                storage = storage,
                assetReader = { path -> runCatching { readAsset(path) }.getOrNull() },
            )
        }
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!isTrustedCaller()) {
            return errorBundle("未授权的调用方")
        }
        val callerPackage = callerEnvironment?.callingPackage ?: callingPackage
        return try {
            when (method) {
                PluginApkProtocol.METHOD_VERSION -> Bundle().apply {
                    putInt(PluginApkProtocol.KEY_VERSION, PluginApkProtocol.VERSION)
                }

                PluginApkProtocol.METHOD_MANIFEST -> jsonBundle(readAsset(MANIFEST_FILE))

                PluginApkProtocol.METHOD_PAGE -> {
                    val path = arg ?: return errorBundle("缺少页面路径")
                    if (!PluginPathRules.isSafeRelativePath(path)) {
                        return errorBundle("页面路径不安全：$path")
                    }
                    jsonBundle(readAsset(path))
                }

                PluginApkProtocol.METHOD_ACTION -> {
                    val request = json.decodeFromString<PluginActionRequest>(
                        arg ?: return errorBundle("缺少 action 请求"),
                    )
                    if (request.pluginId != TravelPlugin.PLUGIN_ID) {
                        return errorBundle("插件 ID 不匹配：${request.pluginId}")
                    }
                    val handler = TravelPlugin.actionHandlers[request.actionId]
                        ?: return errorBundle("未注册的插件动作：${request.actionId}")
                    val actionContext = PluginActionContext(
                        request = request,
                        storage = storage,
                        assetReader = { path ->
                            runCatching { readAsset(path) }.getOrNull()
                        },
                    )
                    val result = if (request.actionId == TravelPlugin.ACTION_SHARE_FOOTPRINT) {
                        // 优先请求宿主代发系统分享面板；
                        // 宿主不支持或分享失败时回退为 ExportImage，由宿主保存到相册。
                        runCatching { shareFootprintPoster(callerPackage) }.getOrNull()
                            ?: handler.handle(actionContext)
                    } else {
                        handler.handle(actionContext)
                    }
                    jsonBundle(json.encodeToString(result))
                }

                PluginApkProtocol.METHOD_DATA -> {
                    val request = json.decodeFromString<PluginPageDataRequest>(
                        arg ?: return errorBundle("缺少数据请求"),
                    )
                    if (request.pluginId != TravelPlugin.PLUGIN_ID) {
                        return errorBundle("插件 ID 不匹配：${request.pluginId}")
                    }
                    val handler = TravelPlugin.dataHandlers["${request.pluginId}/${request.sourceId}"]
                        ?: return errorBundle("未注册的数据源：${request.sourceId}")
                    val result = handler.load(
                        PluginPageDataContext(
                            request = request,
                            storage = storage,
                            assetReader = { path ->
                                runCatching { readAsset(path) }.getOrNull()
                            },
                        ),
                    )
                    jsonBundle(json.encodeToString(result))
                }

                PluginApkProtocol.METHOD_EXPORT_BACKUP -> jsonBundle(storage.exportSnapshot())

                PluginApkProtocol.METHOD_IMPORT_BACKUP -> {
                    val count = storage.importSnapshot(
                        arg ?: return errorBundle("缺少备份数据"),
                    )
                    Bundle().apply {
                        putBoolean(PluginApkProtocol.KEY_OK, true)
                        putInt(KEY_RECORD_COUNT, count)
                    }
                }

                PluginApkProtocol.METHOD_CHUNK -> {
                    val argument = arg ?: return errorBundle("缺少分片参数")
                    val separator = argument.lastIndexOf(':')
                    if (separator <= 0) return errorBundle("分片参数不合法")
                    val id = argument.substring(0, separator)
                    val index = argument.substring(separator + 1).toIntOrNull()
                        ?: return errorBundle("分片序号不合法")
                    val bytes = transferStore.readChunk(id, index)
                        ?: return errorBundle("分片不存在：$id/$index")
                    Bundle().apply {
                        putBoolean(PluginApkProtocol.KEY_OK, true)
                        putString(
                            PluginApkProtocol.KEY_CHUNK_DATA,
                            Base64.encodeToString(bytes, Base64.NO_WRAP),
                        )
                    }
                }

                PluginApkProtocol.METHOD_CHUNK_DONE -> {
                    transferStore.done(arg.orEmpty())
                    Bundle().apply { putBoolean(PluginApkProtocol.KEY_OK, true) }
                }

                else -> errorBundle("未知 provider 方法：$method")
            }
        } catch (error: Exception) {
            errorBundle(error.message ?: "插件执行失败")
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private fun readAsset(path: String): String {
        require(PluginPathRules.isSafeRelativePath(path)) { "插件资产路径不安全：$path" }
        val assets = requireNotNull(context).assets
        val base = "plugins/${TravelPlugin.PLUGIN_ID}/$path"
        // 大型地图资产优先读取紧凑二进制（.tzc），地区索引读取 gzip（.gz）；
        // manifest 与页面保持明文 JSON，旧路径调用方无需感知存储格式。
        readAssetBytes(assets, base + CompactAssetCodec.MAP_ASSET_SUFFIX)?.let { packed ->
            return CompactAssetCodec.decodeMapAssetJson(packed)
        }
        readAssetBytes(assets, base + CompactAssetCodec.TEXT_GZIP_SUFFIX)?.let { packed ->
            return CompactAssetCodec.gunzipToString(packed)
        }
        return assets.open(base)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }

    private fun readAssetBytes(assets: AssetManager, path: String): ByteArray? = try {
        assets.open(path).use { it.readBytes() }
    } catch (_: FileNotFoundException) {
        null
    }

    /**
     * 写入缓存目录后请求宿主代发系统分享面板；失败返回 null 走导出回退。
     *
     * 插件进程没有可见 Activity，直接 `startActivity` 会被 Android 10+ 的后台启动限制拦截，
     * 必须由前台宿主用 `shareFile` 方法调起分享面板。
     */
    private fun shareFootprintPoster(hostPackage: String?): PluginActionResult? {
        val appContext = context ?: return null
        val host = resolveHostProvider(appContext, hostPackage) ?: return null
        val png = TravelPlugin.buildFootprintPng(
            storage = storage,
            assetReader = { path -> runCatching { readAsset(path) }.getOrNull() },
        )
        val directory = File(appContext.cacheDir, FOOTPRINT_DIR).apply { mkdirs() }
        val fileDate = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val file = File(directory, "旅迹-足迹海报-$fileDate.png")
        file.writeBytes(png)
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        appContext.grantUriPermission(host.first, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val request = HostShareFileRequest(
            uri = uri.toString(),
            mimeType = "image/png",
            fileName = file.name,
            title = "分享足迹海报",
        )
        val bundle = runCatching {
            appContext.contentResolver.call(
                Uri.parse("content://${host.second}"),
                PluginHostProtocol.METHOD_SHARE_FILE,
                PluginHostProtocol.json.encodeToString(request),
                null,
            )
        }.getOrNull()
        if (bundle?.getBoolean(PluginHostProtocol.KEY_OK) != true) return null
        return PluginActionResult.ShowMessage("已生成足迹海报，请在分享面板中选择应用")
    }

    /** 解析调用方宿主 provider；同时安装 release/debug 宿主时优先调用方。 */
    private fun resolveHostProvider(context: Context, hostPackage: String?): Pair<String, String>? {
        val intent = Intent(PluginHostProtocol.ACTION_PROVIDER)
        @Suppress("DEPRECATION")
        val providers = context.packageManager
            .queryIntentContentProviders(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val packageName = info.providerInfo?.packageName ?: return@mapNotNull null
                val authority = info.providerInfo?.authority ?: return@mapNotNull null
                packageName to authority
            }
        if (hostPackage != null) {
            providers.firstOrNull { it.first == hostPackage }?.let { return it }
        }
        HOST_PACKAGES.forEach { known ->
            providers.firstOrNull { it.first == known }?.let { return it }
        }
        return null
    }

    private fun jsonBundle(value: String): Bundle {
        val response = transferStore.respond(value)
        response.error?.let { return errorBundle(it) }
        response.inlineJson?.let { inline ->
            return Bundle().apply {
                putBoolean(PluginApkProtocol.KEY_OK, true)
                putString(PluginApkProtocol.KEY_JSON, inline)
            }
        }
        return Bundle().apply {
            putBoolean(PluginApkProtocol.KEY_OK, true)
            putString(PluginApkProtocol.KEY_TRANSFER, response.transferId)
            putInt(PluginApkProtocol.KEY_CHUNKS, response.chunks)
            putInt(PluginApkProtocol.KEY_TOTAL_BYTES, response.totalBytes)
            putString(PluginApkProtocol.KEY_SHA256, response.sha256)
        }
    }

    private fun errorBundle(message: String): Bundle = Bundle().apply {
        putBoolean(PluginApkProtocol.KEY_OK, false)
        putString(PluginApkProtocol.KEY_ERROR, message)
    }

    /** 测试用：覆盖调用方环境；为 null 时读取真实 Binder 与包管理器信息。 */
    internal var callerEnvironment: CallerEnvironment? = null

    private fun isTrustedCaller(): Boolean {
        val override = callerEnvironment
        if (override != null) {
            return CallerTrust.isTrusted(
                callerPackage = override.callingPackage,
                callingUid = override.callingUid,
                myUid = override.myUid,
                selfPackage = override.selfPackage,
                isDebugBuild = override.isDebugBuild,
                signatureOf = override::signatureSha256,
            )
        }
        return CallerTrust.isTrusted(
            callerPackage = callingPackage,
            callingUid = Binder.getCallingUid(),
            myUid = Process.myUid(),
            selfPackage = requireNotNull(context).packageName,
            isDebugBuild = BuildConfig.DEBUG,
            signatureOf = ::signatureSha256,
        )
    }

    /** 调用方 APK 签名证书的 SHA-256 指纹；读不到时返回 null（按不可信处理）。 */
    private fun signatureSha256(packageName: String): String? {
        val packageManager = context?.packageManager ?: return null
        val certificate = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
                info.signingInfo?.apkContentsSigners?.firstOrNull()
                    ?: info.signingInfo?.signingCertificateHistory?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                    .signatures
                    ?.firstOrNull()
            }
        }.getOrNull() ?: return null
        return runCatching {
            MessageDigest.getInstance("SHA-256")
                .digest(certificate.toByteArray())
                .joinToString(separator = "") { byte -> "%02x".format(byte) }
        }.getOrNull()
    }

    private companion object {
        const val MANIFEST_FILE = "manifest.json"
        const val TRANSFER_DIR = "apk_transfers"
        const val FOOTPRINT_DIR = "footprints"
        const val KEY_RECORD_COUNT = "recordCount"
        val HOST_PACKAGES = listOf("com.lifehub.app", "com.lifehub.app.debug")
    }
}
