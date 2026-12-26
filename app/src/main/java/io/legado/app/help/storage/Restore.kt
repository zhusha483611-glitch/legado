package io.legado.app.help.storage

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.jayway.jsonpath.JsonPath
import com.google.gson.JsonParser
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.AppConst.androidId
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.DictRule
import io.legado.app.data.entities.HttpTTS
import io.legado.app.data.entities.KeyboardAssist
import io.legado.app.data.entities.ReadRecord
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RssStar
import io.legado.app.data.entities.RuleSub
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.data.entities.Server
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.LauncherIconHelp
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.upType
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.model.BookCover
import io.legado.app.model.localBook.LocalBook
import io.legado.app.utils.ACache
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.LogUtils
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.getSharedPreferences
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.openInputStream
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.io.FileInputStream
import java.time.LocalDate

/**
 * 恢复
 */
object Restore {

    private val mutex = Mutex()

    private const val TAG = "Restore"

    suspend fun restore(context: Context, uri: Uri) {
        LogUtils.d(TAG, "开始恢复备份 uri:$uri")
        kotlin.runCatching {
            FileUtils.delete(Backup.backupPath)
            if (uri.isContentScheme()) {
                DocumentFile.fromSingleUri(context, uri)!!.openInputStream()!!.use {
                    ZipUtils.unZipToPath(it, Backup.backupPath)
                }
            } else {
                ZipUtils.unZipToPath(File(uri.path!!), Backup.backupPath)
            }
        }.onFailure {
            AppLog.put("复制解压文件出错\n${it.localizedMessage}", it)
            return
        }
        kotlin.runCatching {
            restoreLocked(Backup.backupPath)
            LocalConfig.lastBackup = System.currentTimeMillis()
        }.onFailure {
            appCtx.toastOnUi("恢复备份出错\n${it.localizedMessage}")
            AppLog.put("恢复备份出错\n${it.localizedMessage}", it)
        }
    }

    suspend fun restoreLocked(path: String) {
        mutex.withLock {
            restore(path)
        }
    }

    private suspend fun restore(path: String) {
        preflightBackup(path)
        val aes = BackupAES()
        fileToListT<Book>(path, "bookshelf.json")?.let {
            it.forEach { book ->
                book.upType()
            }
            it.filter { book -> book.isLocal }
                .forEach { book ->
                    book.coverUrl = LocalBook.getCoverPath(book)
                }
            val newBooks = arrayListOf<Book>()
            val ignoreLocalBook = BackupConfig.ignoreLocalBook
            it.forEach { book ->
                if (ignoreLocalBook && book.isLocal) {
                    return@forEach
                }
                if (appDb.bookDao.has(book.bookUrl)) {
                    try {
                        appDb.bookDao.update(book)
                    } catch (_: SQLiteConstraintException) {
                        appDb.bookDao.insert(book)
                    }
                } else {
                    newBooks.add(book)
                }
            }
            appDb.bookDao.insert(*newBooks.toTypedArray())
        }
        fileToListT<Bookmark>(path, "bookmark.json")?.let {
            appDb.bookmarkDao.insert(*it.toTypedArray())
        }
        fileToListT<BookGroup>(path, "bookGroup.json")?.let {
            appDb.bookGroupDao.insert(*it.toTypedArray())
        }
        fileToListT<BookSource>(path, "bookSource.json")?.let {
            appDb.bookSourceDao.insert(*it.toTypedArray())
        } ?: run {
            val bookSourceFile = File(path, "bookSource.json")
            if (bookSourceFile.exists()) {
                val json = bookSourceFile.readText()
                ImportOldData.importOldSource(json)
            }
        }
        fileToListT<RssSource>(path, "rssSources.json")?.let {
            appDb.rssSourceDao.insert(*it.toTypedArray())
        }
        fileToListT<RssStar>(path, "rssStar.json")?.let {
            appDb.rssStarDao.insert(*it.toTypedArray())
        }
        fileToListT<ReplaceRule>(path, "replaceRule.json")?.let {
            appDb.replaceRuleDao.insert(*it.toTypedArray())
        }
        fileToListT<SearchKeyword>(path, "searchHistory.json")?.let {
            appDb.searchKeywordDao.insert(*it.toTypedArray())
        }
        fileToListT<RuleSub>(path, "sourceSub.json")?.let {
            appDb.ruleSubDao.insert(*it.toTypedArray())
        }
        fileToListT<TxtTocRule>(path, "txtTocRule.json")?.let {
            appDb.txtTocRuleDao.insert(*it.toTypedArray())
        }
        fileToListT<HttpTTS>(path, "httpTTS.json")?.let {
            appDb.httpTTSDao.insert(*it.toTypedArray())
        }
        fileToListT<DictRule>(path, "dictRule.json")?.let {
            appDb.dictRuleDao.insert(*it.toTypedArray())
        }
        fileToListT<KeyboardAssist>(path, "keyboardAssists.json")?.let {
            appDb.keyboardAssistsDao.insert(*it.toTypedArray())
        }
        fileToListT<ReadRecord>(path, "readRecord.json")?.let {
            it.forEach { readRecord ->
                //判断是不是本机记录
                if (readRecord.deviceId != androidId) {
                    appDb.readRecordDao.insert(readRecord)
                } else {
                    val time = appDb.readRecordDao
                        .getReadTime(readRecord.deviceId, readRecord.bookName)
                    if (time == null || time < readRecord.readTime) {
                        appDb.readRecordDao.insert(readRecord)
                    }
                }
            }
        }
        File(path, "servers.json").takeIf {
            it.exists()
        }?.runCatching {
            var json = readText()
            if (!json.isJsonArray()) {
                json = aes.decryptStr(json)
            }
            GSON.fromJsonArray<Server>(json).getOrNull()?.let {
                appDb.serverDao.insert(*it.toTypedArray())
            }
        }?.onFailure {
            AppLog.put("恢复服务器配置出错\n${it.localizedMessage}", it)
        }
        File(path, DirectLinkUpload.ruleFileName).takeIf {
            it.exists()
        }?.runCatching {
            val json = readText()
            ACache.get(cacheDir = false).put(DirectLinkUpload.ruleFileName, json)
        }?.onFailure {
            AppLog.put("恢复直链上传出错\n${it.localizedMessage}", it)
        }
        //恢复主题配置
        File(path, ThemeConfig.configFileName).takeIf {
            it.exists()
        }?.runCatching {
            FileUtils.delete(ThemeConfig.configFilePath)
            copyTo(File(ThemeConfig.configFilePath))
            ThemeConfig.upConfig()
        }?.onFailure {
            AppLog.put("恢复主题出错\n${it.localizedMessage}", it)
        }
        File(path, BookCover.configFileName).takeIf {
            it.exists()
        }?.runCatching {
            val json = readText()
            BookCover.saveCoverRule(json)
        }?.onFailure {
            AppLog.put("恢复封面规则出错\n${it.localizedMessage}", it)
        }
        if (!BackupConfig.ignoreReadConfig) {
            //恢复阅读界面配置
            File(path, ReadBookConfig.configFileName).takeIf {
                it.exists()
            }?.runCatching {
                FileUtils.delete(ReadBookConfig.configFilePath)
                copyTo(File(ReadBookConfig.configFilePath))
                ReadBookConfig.initConfigs()
            }?.onFailure {
                AppLog.put("恢复阅读界面出错\n${it.localizedMessage}", it)
            }
            File(path, ReadBookConfig.shareConfigFileName).takeIf {
                it.exists()
            }?.runCatching {
                FileUtils.delete(ReadBookConfig.shareConfigFilePath)
                copyTo(File(ReadBookConfig.shareConfigFilePath))
                ReadBookConfig.initShareConfig()
            }?.onFailure {
                AppLog.put("恢复阅读界面出错\n${it.localizedMessage}", it)
            }
        }
        //AppWebDav.downBgs()
        appCtx.getSharedPreferences(path, "config")?.all?.let { map ->
            val edit = appCtx.defaultSharedPreferences.edit()

            map.forEach { (key, value) ->
                if (BackupConfig.keyIsNotIgnore(key)) {
                    when (key) {
                        PreferKey.webDavPassword -> {
                            kotlin.runCatching {
                                aes.decryptStr(value.toString())
                            }.getOrNull()?.let {
                                edit.putString(key, it)
                            } ?: let {
                                if (appCtx.getPrefString(PreferKey.webDavPassword)
                                        .isNullOrBlank()
                                ) {
                                    edit.putString(key, value.toString())
                                }
                            }
                        }

                        else -> when (value) {
                            is Int -> edit.putInt(key, value)
                            is Boolean -> edit.putBoolean(key, value)
                            is Long -> edit.putLong(key, value)
                            is Float -> edit.putFloat(key, value)
                            is String -> edit.putString(key, value)
                        }
                    }
                }
            }
            edit.apply()
        }
        ReadBookConfig.apply {
            comicStyleSelect = appCtx.getPrefInt(PreferKey.comicStyleSelect)
            readStyleSelect = appCtx.getPrefInt(PreferKey.readStyleSelect)
            shareLayout = appCtx.getPrefBoolean(PreferKey.shareLayout)
            hideStatusBar = appCtx.getPrefBoolean(PreferKey.hideStatusBar)
            hideNavigationBar = appCtx.getPrefBoolean(PreferKey.hideNavigationBar)
            autoReadSpeed = appCtx.getPrefInt(PreferKey.autoReadSpeed, 46)
        }
        appCtx.toastOnUi(R.string.restore_success)
        withContext(Main) {
            delay(100)
            if (!BuildConfig.DEBUG) {
                LauncherIconHelp.changeIcon(appCtx.getPrefString(PreferKey.launcherIcon))
            }
            ThemeConfig.applyDayNight(appCtx)
        }
    }

    internal fun preflightBackup(path: String) {
        preflightBookshelf(path)
        preflightTypedList<Bookmark>(path, "bookmark.json")
        preflightTypedList<BookGroup>(path, "bookGroup.json")
        preflightBookSource(path)
        preflightTypedList<RssSource>(path, "rssSources.json")
        preflightTypedList<RssStar>(path, "rssStar.json")
        preflightTypedList<ReplaceRule>(path, "replaceRule.json")
        preflightTypedList<SearchKeyword>(path, "searchHistory.json")
        preflightTypedList<RuleSub>(path, "sourceSub.json")
        preflightTypedList<TxtTocRule>(path, "txtTocRule.json")
        preflightTypedList<HttpTTS>(path, "httpTTS.json")
        preflightTypedList<DictRule>(path, "dictRule.json")
        preflightTypedList<KeyboardAssist>(path, "keyboardAssists.json")
        preflightTypedList<ReadRecord>(path, "readRecord.json")
        File(path, "servers.json").takeIf { it.exists() }?.let { file ->
            val aes = BackupAES()
            val json = file.readText().let { if (it.isJsonArray()) it else aes.decryptStr(it) }
            preflightTypedJsonList<Server>(json, "servers.json")
        }
    }

    private inline fun <reified T> preflightTypedList(path: String, fileName: String) {
        val file = File(path, fileName)
        if (!file.exists()) return
        preflightTypedJsonList<T>(file.readText(), fileName)
    }

    private fun preflightBookshelf(path: String) {
        val file = File(path, "bookshelf.json")
        if (!file.exists()) return
        preflightJsonList(file.readText(), "bookshelf.json").forEach { element ->
            val book = element.asJsonObject
            val requiredStringFields = listOf("bookUrl", "tocUrl", "origin", "originName", "name", "author")
            requiredStringFields.forEach { field ->
                require(book.get(field).isMissingOrJsonString()) { "bookshelf.json 字段格式错误: $field" }
            }
            val nullableStringFields = listOf(
                "kind",
                "customTag", "coverUrl", "customCoverUrl", "intro", "customIntro", "charset",
                "latestChapterTitle", "durChapterTitle", "wordCount", "variable"
            )
            nullableStringFields.forEach { field ->
                require(book.get(field).isNullOrString()) { "bookshelf.json 字段格式错误: $field" }
            }
            val numberFields = listOf(
                "type", "group", "latestChapterTime", "lastCheckTime", "lastCheckCount",
                "totalChapterNum", "durChapterIndex", "durChapterPos", "durChapterTime",
                "order", "originOrder", "syncTime"
            )
            numberFields.forEach { field ->
                require(book.get(field).isNullOrNumber()) { "bookshelf.json 字段格式错误: $field" }
            }
            require(book.get("canUpdate").isNullOrBoolean()) {
                "bookshelf.json 字段格式错误: canUpdate"
            }
            require(book.get("readConfig").isNullOrObject()) {
                "bookshelf.json 字段格式错误: readConfig"
            }
            book.get("readConfig")?.takeIf { it.isJsonObject }?.asJsonObject?.let { config ->
                require(config.get("reverseToc").isNullOrBoolean()) { "bookshelf.json 字段格式错误: readConfig.reverseToc" }
                require(config.get("pageAnim").isNullOrNumber()) { "bookshelf.json 字段格式错误: readConfig.pageAnim" }
                require(config.get("reSegment").isNullOrBoolean()) { "bookshelf.json 字段格式错误: readConfig.reSegment" }
                require(config.get("imageStyle").isNullOrString()) { "bookshelf.json 字段格式错误: readConfig.imageStyle" }
                require(config.get("useReplaceRule").isNullOrBoolean()) { "bookshelf.json 字段格式错误: readConfig.useReplaceRule" }
                require(config.get("delTag").isNullOrNumber()) { "bookshelf.json 字段格式错误: readConfig.delTag" }
                require(config.get("ttsEngine").isNullOrString()) { "bookshelf.json 字段格式错误: readConfig.ttsEngine" }
                require(config.get("splitLongChapter").isNullOrBoolean()) { "bookshelf.json 字段格式错误: readConfig.splitLongChapter" }
                require(config.get("readSimulating").isNullOrBoolean()) { "bookshelf.json 字段格式错误: readConfig.readSimulating" }
                config.get("startDate")?.takeIf { !it.isJsonNull }?.let {
                    require(it.isJsonPrimitive && it.asJsonPrimitive.isString) {
                        "bookshelf.json 字段格式错误: readConfig.startDate"
                    }
                    LocalDate.parse(it.asString)
                }
                require(config.get("startChapter").isNullOrNumber()) { "bookshelf.json 字段格式错误: readConfig.startChapter" }
                require(config.get("dailyChapters").isNullOrNumber()) { "bookshelf.json 字段格式错误: readConfig.dailyChapters" }
            }
        }
    }

    private fun com.google.gson.JsonElement?.isMissingOrJsonString() =
        this == null || (isJsonPrimitive && asJsonPrimitive.isString)

    private fun com.google.gson.JsonElement?.isNullOrString() =
        this == null || isJsonNull || (isJsonPrimitive && asJsonPrimitive.isString)

    private fun com.google.gson.JsonElement?.isNullOrNumber() =
        this == null || isJsonNull || (isJsonPrimitive &&
            (asJsonPrimitive.isNumber || asJsonPrimitive.isString))

    private fun com.google.gson.JsonElement?.isNullOrBoolean() =
        this == null || isJsonNull || (isJsonPrimitive && asJsonPrimitive.isBoolean)

    private fun com.google.gson.JsonElement?.isNullOrObject() =
        this == null || isJsonNull || isJsonObject

    private inline fun <reified T> preflightTypedJsonList(json: String, fileName: String) {
        preflightJsonList(json, fileName)
        GSON.fromJsonArray<T>(json).getOrThrow()
    }

    private fun preflightBookSource(path: String) {
        val file = File(path, "bookSource.json")
        if (!file.exists()) return
        val json = file.readText()
        val members = preflightJsonList(json, "bookSource.json")
        if (GSON.fromJsonArray<BookSource>(json).isFailure) {
            require(members.any { member ->
                val source = member.asJsonObject
                source.get("bookSourceType")?.let {
                    it.isJsonPrimitive && it.asJsonPrimitive.isString
                } == true || source.has("ruleSearchUrl") || source.has("ruleFindUrl") ||
                    source.has("ruleBookContent")
            }) { "bookSource.json 格式错误" }
            members.forEach { ImportOldData.fromOldBookSource(JsonPath.parse(it.toString())) }
        }
    }

    private fun preflightJsonList(json: String, fileName: String): com.google.gson.JsonArray {
        val root = JsonParser.parseString(json)
        require(root.isJsonArray && root.asJsonArray.all { it.isJsonObject }) {
            "$fileName 格式错误"
        }
        return root.asJsonArray
    }

    private inline fun <reified T> fileToListT(path: String, fileName: String): List<T>? {
        try {
            val file = File(path, fileName)
            if (file.exists()) {
                LogUtils.d(TAG, "阅读恢复备份 $fileName 文件大小 ${file.length()}")
                FileInputStream(file).use {
                    return GSON.fromJsonArray<T>(it).getOrThrow().also { list ->
                        LogUtils.d(TAG, "阅读恢复备份 $fileName 列表大小 ${list.size}")
                    }
                }
            } else {
                LogUtils.d(TAG, "阅读恢复备份 $fileName 文件不存在")
            }
        } catch (e: Exception) {
            AppLog.put("$fileName\n读取解析出错\n${e.localizedMessage}", e)
            appCtx.toastOnUi("$fileName\n读取文件出错\n${e.localizedMessage}")
        }
        return null
    }

}
