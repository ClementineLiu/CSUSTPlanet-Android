package com.zhelearn.csustplanet.data.questionbank

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.zhelearn.csustplanet.BuildConfig
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
private data class GitHubTreeResponse(
    val tree: List<GitHubTreeEntry> = emptyList(),
)

@Serializable
private data class GitHubTreeEntry(
    val path: String = "",
    val type: String = "",
    val size: Long = 0L,
)

internal class QuestionBankRepository(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val indexCacheFile = File(appContext.filesDir, "question_bank/index_cache.json")
    private val filesCacheDir = File(appContext.cacheDir, "question_bank_files")
    private val _cacheVersion = MutableStateFlow(0L)
    val cacheVersion: StateFlow<Long> = _cacheVersion.asStateFlow()

    private val preferencesStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { File(appContext.noBackupFilesDir, "question_bank.preferences_pb") },
    )
    private val mirrorKey = stringPreferencesKey("mirror")
    private val favoriteCoursesKey = stringSetPreferencesKey("favorite_courses")
    private val favoriteFilesKey = stringSetPreferencesKey("favorite_files")
    private val hasSeenAboutNoticeKey = booleanPreferencesKey("has_seen_about_notice")

    val preferences: Flow<QuestionBankPreferences> = preferencesStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            val mirror = prefs[mirrorKey]?.let { raw ->
                QuestionBankMirror.entries.firstOrNull { it.preferenceValue == raw }
            } ?: QuestionBankMirror.JsDelivr
            QuestionBankPreferences(
                mirror = mirror,
                favoriteCourses = prefs[favoriteCoursesKey].orEmpty(),
                favoriteFiles = prefs[favoriteFilesKey].orEmpty(),
                hasSeenAboutNotice = prefs[hasSeenAboutNoticeKey] ?: false,
            )
        }

    suspend fun setMirror(mirror: QuestionBankMirror) {
        preferencesStore.edit { prefs ->
            prefs[mirrorKey] = mirror.preferenceValue
        }
    }

    suspend fun markAboutNoticeSeen() {
        preferencesStore.edit { prefs ->
            prefs[hasSeenAboutNoticeKey] = true
        }
    }

    suspend fun toggleFavoriteCourse(courseName: String) {
        preferencesStore.edit { prefs ->
            val current = prefs[favoriteCoursesKey].orEmpty().toMutableSet()
            if (!current.add(courseName)) current.remove(courseName)
            prefs[favoriteCoursesKey] = current
        }
    }

    suspend fun toggleFavoriteFile(filePath: String) {
        preferencesStore.edit { prefs ->
            val current = prefs[favoriteFilesKey].orEmpty().toMutableSet()
            if (!current.add(filePath)) current.remove(filePath)
            prefs[favoriteFilesKey] = current
        }
    }

    suspend fun loadCatalog(): QuestionBankCatalog = withContext(Dispatchers.IO) {
        val cachedSnapshot = if (indexCacheFile.isFile) {
            runCatching {
                json.decodeFromString<QuestionBankSnapshot>(indexCacheFile.readText())
            }.getOrNull()
        } else {
            null
        }
        val snapshot = cachedSnapshot ?: readBundledSnapshot()
        snapshot.toCatalog()
    }

    suspend fun syncCatalogFromRemote(): QuestionBankCatalog = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/$QUESTION_BANK_OWNER/$QUESTION_BANK_REPO/git/trees/$QUESTION_BANK_BRANCH?recursive=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CSUSTPlanet/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .build()
        val responseBody = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Empty response")
        }
        val tree = json.decodeFromString<GitHubTreeResponse>(responseBody)
        val files = tree.tree
            .asSequence()
            .filter { it.type == "blob" && !isIgnoredFile(it.path) }
            .map { QuestionBankSnapshotFile(path = it.path, size = it.size) }
            .toList()
        if (files.isEmpty()) throw IOException("Empty repository tree")

        val snapshot = QuestionBankSnapshot(
            owner = QUESTION_BANK_OWNER,
            repo = QUESTION_BANK_REPO,
            branch = QUESTION_BANK_BRANCH,
            syncedAt = LocalDate.now().toString(),
            files = files,
        )
        runCatching {
            indexCacheFile.parentFile?.mkdirs()
            indexCacheFile.writeText(json.encodeToString(QuestionBankSnapshot.serializer(), snapshot))
        }
        snapshot.toCatalog()
    }

    fun getCachedFile(repoPath: String): File? {
        val target = cacheTargetFor(repoPath)
        return target.takeIf { it.isFile && it.length() > 0L }
    }

    fun listCachedPaths(allFiles: List<QuestionBankFile>): Set<String> =
        allFiles.asSequence()
            .filter { getCachedFile(it.path) != null }
            .map { it.path }
            .toSet()

    suspend fun getTotalCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        if (!filesCacheDir.exists()) return@withContext 0L
        filesCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun deleteCachedFile(repoPath: String) = withContext(Dispatchers.IO) {
        val target = cacheTargetFor(repoPath)
        target.delete()
        target.parentFile?.takeIf { it != filesCacheDir && it.listFiles().isNullOrEmpty() }?.delete()
        _cacheVersion.value++
    }

    suspend fun clearAllCachedFiles() = withContext(Dispatchers.IO) {
        if (filesCacheDir.exists()) {
            filesCacheDir.deleteRecursively()
        }
        _cacheVersion.value++
    }

    suspend fun downloadFile(
        repoPath: String,
        preferredMirror: QuestionBankMirror,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        getCachedFile(repoPath)?.let { existing ->
            onProgress(1f)
            return@withContext existing
        }

        val target = cacheTargetFor(repoPath)
        target.parentFile?.mkdirs()
        val tempFile = File(target.parentFile, "${target.name}.part")
        var lastError: IOException? = null

        for (mirror in preferredMirror.fallbackOrder()) {
            val url = mirror.rawUrl(repoPath)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "CSUSTPlanet/${BuildConfig.VERSION_NAME}")
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} (${mirror.preferenceValue})")
                    }
                    val body = response.body ?: throw IOException("Empty body")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0L) {
                                    onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                if (tempFile.length() <= 0L) throw IOException("Downloaded empty file")
                if (target.exists()) target.delete()
                if (!tempFile.renameTo(target)) {
                    tempFile.copyTo(target, overwrite = true)
                    tempFile.delete()
                }
                _cacheVersion.value++
                onProgress(1f)
                return@withContext target
            } catch (error: IOException) {
                tempFile.delete()
                lastError = error
            }
        }

        throw lastError ?: IOException("Failed to download $repoPath")
    }

    suspend fun readTextContent(
        repoPath: String,
        preferredMirror: QuestionBankMirror,
    ): String = withContext(Dispatchers.IO) {
        val file = downloadFile(repoPath, preferredMirror)
        val bytes = file.readBytes()
        decodeTextSmartly(bytes)
    }

    fun getShareUri(file: File): Uri =
        FileProvider.getUriForFile(appContext, "${BuildConfig.APPLICATION_ID}.fileprovider", file)

    private fun readBundledSnapshot(): QuestionBankSnapshot {
        val text = appContext.assets.open("question_bank_snapshot.json")
            .bufferedReader()
            .use { it.readText() }
        return json.decodeFromString(text)
    }

    private fun cacheTargetFor(repoPath: String): File {
        val hash = sha256Prefix(repoPath)
        val originalName = repoPath.substringAfterLast('/')
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .ifBlank { "file" }
        return File(File(filesCacheDir, hash), originalName)
    }

    private fun sha256Prefix(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun QuestionBankSnapshot.toCatalog(): QuestionBankCatalog {
        var rootReadme: String? = null
        val courseFiles = LinkedHashMap<String, MutableList<QuestionBankFile>>()

        for (entry in files) {
            if (isIgnoredFile(entry.path)) continue
            val slashIndex = entry.path.indexOf('/')
            if (slashIndex < 0) {
                if (entry.path.equals("README.md", ignoreCase = true)) {
                    rootReadme = entry.path
                }
                continue
            }
            val courseName = entry.path.substring(0, slashIndex)
            val rest = entry.path.substring(slashIndex + 1)
            val lastSlash = rest.lastIndexOf('/')
            val relativeDir = if (lastSlash >= 0) rest.substring(0, lastSlash) else ""
            val fileName = if (lastSlash >= 0) rest.substring(lastSlash + 1) else rest
            val fileType = QuestionBankFileType.fromFileName(fileName)
            val isGuide = relativeDir.isEmpty() && isCourseGuideName(fileName)

            val file = QuestionBankFile(
                path = entry.path,
                name = fileName,
                courseName = courseName,
                relativeDir = relativeDir,
                sizeBytes = entry.size,
                fileType = fileType,
                isGuideFile = isGuide,
            )
            courseFiles.getOrPut(courseName) { mutableListOf() }.add(file)
        }

        val courses = courseFiles.entries.map { (courseName, items) ->
            val sortedItems = items.sortedWith(
                compareBy<QuestionBankFile>({ !it.isGuideFile }, { it.relativeDir }, { it.name }),
            )
            val guideFile = sortedItems.firstOrNull { it.isGuideFile }
            QuestionBankCourse(
                name = courseName,
                files = sortedItems,
                guideFile = guideFile,
                totalSizeBytes = sortedItems.sumOf { it.sizeBytes },
            )
        }.sortedBy { it.name }

        val allFiles = courses.flatMap { it.files }
        return QuestionBankCatalog(
            owner = owner,
            repo = repo,
            branch = branch,
            syncedAt = syncedAt,
            courses = courses,
            allFiles = allFiles,
            rootReadmePath = rootReadme,
        )
    }

    private val excludedRepoPaths = setOf(
        "Java程序设计/唐老师/README.md",
        "计算机组成原理（计通）/实验/README.md",
        "读我.txt",
        "嵌入式/嵌入式上/readme.md",
        "高等数学/2024-2025-2 高等数学A（二） 期中/README.md",
    )

    private fun isIgnoredFile(path: String): Boolean {
        if (path in excludedRepoPaths) return true
        val name = path.substringAfterLast('/')
        return name.startsWith("~$") || name == ".DS_Store" || name == "Thumbs.db"
    }

    private fun isCourseGuideName(name: String): Boolean {
        val lower = name.lowercase()
        return lower == "readme.md" ||
            lower == "readme" ||
            lower == "readme.txt" ||
            lower.contains("说明.txt") ||
            lower.contains("一定要读读本文件")
    }

    private fun decodeTextSmartly(bytes: ByteArray): String {
        val utf8 = bytes.toString(Charsets.UTF_8)
        // If UTF-8 decoding produces replacement chars, fall back to GB18030/GBK for legacy Chinese text files.
        return if ('\uFFFD' in utf8) {
            runCatching { bytes.toString(Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }
}
