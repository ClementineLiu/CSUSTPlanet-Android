package com.zhelearn.csustplanet.ui.features.questionbank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhelearn.csustplanet.R
import com.zhelearn.csustplanet.data.questionbank.QuestionBankCatalog
import com.zhelearn.csustplanet.data.questionbank.QuestionBankCourse
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFile
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFileFilter
import com.zhelearn.csustplanet.data.questionbank.QuestionBankMirror
import com.zhelearn.csustplanet.data.questionbank.QuestionBankRepository
import com.zhelearn.csustplanet.ui.components.ErrorMessage
import com.zhelearn.csustplanet.ui.components.toErrorMessage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class QuestionBankTabFilter {
    ALL,
    FAVORITES,
    CACHED,
}

internal data class GuideLoadState(
    val isLoading: Boolean = false,
    val content: String? = null,
    val hasError: Boolean = false,
)

internal data class QuestionBankUiState(
    val catalog: QuestionBankCatalog? = null,
    val mirror: QuestionBankMirror = QuestionBankMirror.JsDelivr,
    val favoriteCourses: Set<String> = emptySet(),
    val favoriteFiles: Set<String> = emptySet(),
    val hasLoadedPreferences: Boolean = false,
    val hasSeenAboutNotice: Boolean = false,
    val cachedPaths: Set<String> = emptySet(),
    val totalCacheBytes: Long = 0L,
    val searchQuery: String = "",
    val tabFilter: QuestionBankTabFilter = QuestionBankTabFilter.ALL,
    val fileFilter: QuestionBankFileFilter = QuestionBankFileFilter.ALL,
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val guideStates: Map<String, GuideLoadState> = emptyMap(),
    val snackbarMessage: ErrorMessage? = null,
) {
    val isFileSearchMode: Boolean
        get() = searchQuery.isNotBlank() ||
            fileFilter != QuestionBankFileFilter.ALL ||
            tabFilter == QuestionBankTabFilter.CACHED

    val displayedCourses: List<QuestionBankCourse>
        get() {
            val courses = catalog?.courses.orEmpty()
            val filtered = when (tabFilter) {
                QuestionBankTabFilter.FAVORITES -> courses.filter { it.name in favoriteCourses }
                else -> courses
            }
            return filtered.sortedWith(
                compareByDescending<QuestionBankCourse> { it.name in favoriteCourses }
                    .thenBy { it.name },
            )
        }

    val displayedFiles: List<QuestionBankFile>
        get() {
            val allFiles = catalog?.allFiles.orEmpty()
            val query = searchQuery.trim().lowercase()
            return allFiles.filter { file ->
                val matchesTab = when (tabFilter) {
                    QuestionBankTabFilter.ALL -> true
                    QuestionBankTabFilter.FAVORITES -> file.path in favoriteFiles || file.courseName in favoriteCourses
                    QuestionBankTabFilter.CACHED -> file.path in cachedPaths
                }
                val matchesType = fileFilter.matches(file.fileType)
                val matchesQuery = query.isEmpty() ||
                    file.name.lowercase().contains(query) ||
                    file.courseName.lowercase().contains(query) ||
                    file.relativeDir.lowercase().contains(query)
                matchesTab && matchesType && matchesQuery
            }
        }

    val cachedFiles: List<QuestionBankFile>
        get() = catalog?.allFiles.orEmpty().filter { it.path in cachedPaths }

    fun courseByName(courseName: String): QuestionBankCourse? =
        catalog?.courses?.firstOrNull { it.name == courseName }

    fun fileByPath(path: String): QuestionBankFile? =
        catalog?.allFiles?.firstOrNull { it.path == path }
}

internal class QuestionBankViewModel(
    private val repository: QuestionBankRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(QuestionBankUiState())
    val state: StateFlow<QuestionBankUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.preferences.collect { prefs ->
                mutableState.update {
                    it.copy(
                        mirror = prefs.mirror,
                        favoriteCourses = prefs.favoriteCourses,
                        favoriteFiles = prefs.favoriteFiles,
                        hasLoadedPreferences = true,
                        hasSeenAboutNotice = prefs.hasSeenAboutNotice,
                    )
                }
            }
        }
        viewModelScope.launch {
            loadInitialCatalog()
        }
        viewModelScope.launch {
            repository.cacheVersion.drop(1).collect {
                refreshCacheStats()
            }
        }
    }

    private suspend fun loadInitialCatalog() {
        mutableState.update { it.copy(isLoading = true) }
        try {
            val catalog = repository.loadCatalog()
            val cachedPaths = repository.listCachedPaths(catalog.allFiles)
            val cacheBytes = repository.getTotalCacheSizeBytes()
            mutableState.update {
                it.copy(
                    catalog = catalog,
                    cachedPaths = cachedPaths,
                    totalCacheBytes = cacheBytes,
                    isLoading = false,
                )
            }
        } catch (error: Exception) {
            mutableState.update {
                it.copy(
                    isLoading = false,
                    snackbarMessage = error.toErrorMessage(R.string.question_bank_sync_error),
                )
            }
        }
    }

    fun syncCatalog() {
        if (mutableState.value.isSyncing) return
        viewModelScope.launch {
            mutableState.update { it.copy(isSyncing = true) }
            try {
                val fresh = repository.syncCatalogFromRemote()
                val cachedPaths = repository.listCachedPaths(fresh.allFiles)
                val cacheBytes = repository.getTotalCacheSizeBytes()
                mutableState.update {
                    it.copy(
                        catalog = fresh,
                        cachedPaths = cachedPaths,
                        totalCacheBytes = cacheBytes,
                        isSyncing = false,
                        snackbarMessage = ErrorMessage(null, R.string.question_bank_sync_success),
                    )
                }
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(
                        isSyncing = false,
                        snackbarMessage = error.toErrorMessage(R.string.question_bank_sync_error),
                    )
                }
            }
        }
    }

    fun selectMirror(mirror: QuestionBankMirror) {
        viewModelScope.launch {
            repository.setMirror(mirror)
        }
    }

    fun markAboutNoticeSeen() {
        if (mutableState.value.hasSeenAboutNotice) return
        mutableState.update { it.copy(hasSeenAboutNotice = true) }
        viewModelScope.launch {
            repository.markAboutNoticeSeen()
        }
    }

    fun updateSearchQuery(query: String) {
        mutableState.update { it.copy(searchQuery = query) }
    }

    fun selectTabFilter(filter: QuestionBankTabFilter) {
        mutableState.update { it.copy(tabFilter = filter) }
    }

    fun selectFileFilter(filter: QuestionBankFileFilter) {
        mutableState.update { it.copy(fileFilter = filter) }
    }

    fun toggleFavoriteCourse(courseName: String) {
        viewModelScope.launch {
            repository.toggleFavoriteCourse(courseName)
        }
    }

    fun toggleFavoriteFile(filePath: String) {
        viewModelScope.launch {
            repository.toggleFavoriteFile(filePath)
        }
    }

    fun loadCourseGuide(courseName: String, forceReload: Boolean = false) {
        val course = mutableState.value.courseByName(courseName) ?: return
        val guideFile = course.guideFile ?: return
        val existing = mutableState.value.guideStates[courseName]
        if (!forceReload && (existing?.isLoading == true || existing?.content != null)) return

        viewModelScope.launch {
            mutableState.update { state ->
                state.copy(
                    guideStates = state.guideStates + (courseName to GuideLoadState(isLoading = true)),
                )
            }
            try {
                val content = repository.readTextContent(guideFile.path, mutableState.value.mirror)
                refreshCacheStats()
                mutableState.update { state ->
                    state.copy(
                        guideStates = state.guideStates + (courseName to GuideLoadState(content = content)),
                    )
                }
            } catch (_: Exception) {
                mutableState.update { state ->
                    state.copy(
                        guideStates = state.guideStates + (courseName to GuideLoadState(hasError = true)),
                    )
                }
            }
        }
    }

    fun downloadAndExecute(
        file: QuestionBankFile,
        onReady: (File) -> Unit,
    ) {
        if (file.path in mutableState.value.downloadingProgress) return
        viewModelScope.launch {
            mutableState.update { state ->
                state.copy(downloadingProgress = state.downloadingProgress + (file.path to 0f))
            }
            try {
                val localFile = repository.downloadFile(
                    repoPath = file.path,
                    preferredMirror = mutableState.value.mirror,
                    onProgress = { progress ->
                        mutableState.update { state ->
                            state.copy(downloadingProgress = state.downloadingProgress + (file.path to progress))
                        }
                    },
                )
                refreshCacheStats()
                mutableState.update { state ->
                    state.copy(downloadingProgress = state.downloadingProgress - file.path)
                }
                onReady(localFile)
            } catch (error: Exception) {
                mutableState.update { state ->
                    state.copy(
                        downloadingProgress = state.downloadingProgress - file.path,
                        snackbarMessage = error.toErrorMessage(R.string.question_bank_download_error),
                    )
                }
            }
        }
    }

    fun deleteCachedFile(filePath: String) {
        viewModelScope.launch {
            repository.deleteCachedFile(filePath)
            refreshCacheStats()
        }
    }

    fun clearAllCache() {
        viewModelScope.launch {
            repository.clearAllCachedFiles()
            refreshCacheStats()
            mutableState.update {
                it.copy(snackbarMessage = ErrorMessage(null, R.string.question_bank_cache_cleared))
            }
        }
    }

    fun showMessage(resId: Int) {
        mutableState.update { it.copy(snackbarMessage = ErrorMessage(null, resId)) }
    }

    fun clearSnackbar() {
        mutableState.update { it.copy(snackbarMessage = null) }
    }

    private suspend fun refreshCacheStats() {
        val allFiles = mutableState.value.catalog?.allFiles.orEmpty()
        val cachedPaths = repository.listCachedPaths(allFiles)
        val totalBytes = repository.getTotalCacheSizeBytes()
        mutableState.update {
            it.copy(cachedPaths = cachedPaths, totalCacheBytes = totalBytes)
        }
    }
}
