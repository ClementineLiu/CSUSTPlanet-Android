package com.zhelearn.csustplanet.ui.features.questionbank

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhelearn.csustplanet.R
import com.zhelearn.csustplanet.data.questionbank.PLANET_GITHUB_URL
import com.zhelearn.csustplanet.data.questionbank.PLANET_MAINTAINER_EMAIL
import com.zhelearn.csustplanet.data.questionbank.QUESTION_BANK_GITEE_URL
import com.zhelearn.csustplanet.data.questionbank.QUESTION_BANK_GITHUB_URL
import com.zhelearn.csustplanet.data.questionbank.QUESTION_BANK_MAINTAINER_EMAIL
import com.zhelearn.csustplanet.data.questionbank.QuestionBankCourse
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFile
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFileFilter
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFileType
import com.zhelearn.csustplanet.data.questionbank.QuestionBankMirror
import com.zhelearn.csustplanet.data.questionbank.formatFileSize
import com.zhelearn.csustplanet.ui.components.PageTopAppBar
import com.zhelearn.csustplanet.ui.components.SearchField
import com.zhelearn.csustplanet.ui.components.SnackbarMessage
import com.zhelearn.csustplanet.ui.components.centeredContentWidth

@Composable
internal fun QuestionBankScreen(
    state: QuestionBankUiState,
    onBack: () -> Unit,
    onSync: () -> Unit,
    onSelectMirror: (QuestionBankMirror) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTabFilter: (QuestionBankTabFilter) -> Unit,
    onSelectFileFilter: (QuestionBankFileFilter) -> Unit,
    onToggleFavoriteCourse: (String) -> Unit,
    onToggleFavoriteFile: (String) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenFile: (QuestionBankFile) -> Unit,
    onOpenExternal: (QuestionBankFile) -> Unit,
    onShareFile: (QuestionBankFile) -> Unit,
    onDeleteCachedFile: (String) -> Unit,
    onClearAllCache: () -> Unit,
    onMarkAboutNoticeSeen: () -> Unit,
    onClearSnackbar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessage(snackbarHostState, state.snackbarMessage, onClearSnackbar)

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showCacheDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showContributeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.hasLoadedPreferences, state.hasSeenAboutNotice) {
        if (state.hasLoadedPreferences && !state.hasSeenAboutNotice) {
            showAboutDialog = true
        }
    }

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = stringResource(R.string.question_bank_title),
                subtitle = state.catalog?.syncedAt?.takeIf { it.isNotBlank() }?.let {
                    stringResource(R.string.question_bank_synced_at, it)
                },
                onBack = onBack,
                actions = {
                    IconButton(onClick = onSync, enabled = !state.isSyncing) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Outlined.Sync,
                                contentDescription = stringResource(R.string.question_bank_sync),
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { moreMenuExpanded = true }) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.question_bank_more),
                            )
                        }
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                        ) {
                            Text(
                                text = stringResource(R.string.question_bank_mirror_section),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                            listOf(
                                QuestionBankMirror.JsDelivr to R.string.question_bank_mirror_jsdelivr,
                                QuestionBankMirror.Gitee to R.string.question_bank_mirror_gitee,
                                QuestionBankMirror.GitHub to R.string.question_bank_mirror_github,
                            ).forEach { (mirror, labelRes) ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    trailingIcon = if (state.mirror == mirror) {
                                        {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onSelectMirror(mirror)
                                    },
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.question_bank_cache_manage)) },
                                leadingIcon = { Icon(Icons.Outlined.Storage, contentDescription = null) },
                                onClick = {
                                    moreMenuExpanded = false
                                    showCacheDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.question_bank_contribute_menu)) },
                                leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                                onClick = {
                                    moreMenuExpanded = false
                                    showContributeDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.question_bank_about_source)) },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                onClick = {
                                    moreMenuExpanded = false
                                    showAboutDialog = true
                                },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .centeredContentWidth(),
        ) {
            SearchField(
                query = state.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = stringResource(R.string.question_bank_search_placeholder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "tab_all") {
                    FilterChip(
                        selected = state.tabFilter == QuestionBankTabFilter.ALL &&
                            state.fileFilter == QuestionBankFileFilter.ALL,
                        onClick = {
                            onSelectTabFilter(QuestionBankTabFilter.ALL)
                            onSelectFileFilter(QuestionBankFileFilter.ALL)
                        },
                        label = { Text(stringResource(R.string.question_bank_filter_all)) },
                    )
                }
                item(key = "tab_favorites") {
                    FilterChip(
                        selected = state.tabFilter == QuestionBankTabFilter.FAVORITES,
                        onClick = {
                            onSelectTabFilter(
                                if (state.tabFilter == QuestionBankTabFilter.FAVORITES) {
                                    QuestionBankTabFilter.ALL
                                } else {
                                    QuestionBankTabFilter.FAVORITES
                                },
                            )
                        },
                        label = { Text(stringResource(R.string.question_bank_filter_favorites)) },
                    )
                }
                item(key = "tab_cached") {
                    FilterChip(
                        selected = state.tabFilter == QuestionBankTabFilter.CACHED,
                        onClick = {
                            onSelectTabFilter(
                                if (state.tabFilter == QuestionBankTabFilter.CACHED) {
                                    QuestionBankTabFilter.ALL
                                } else {
                                    QuestionBankTabFilter.CACHED
                                },
                            )
                        },
                        label = { Text(stringResource(R.string.question_bank_filter_cached)) },
                    )
                }
                val typeChips = listOf(
                    QuestionBankFileFilter.PDF to R.string.question_bank_filter_pdf,
                    QuestionBankFileFilter.WORD to R.string.question_bank_filter_word,
                    QuestionBankFileFilter.IMAGE to R.string.question_bank_filter_image,
                    QuestionBankFileFilter.DOCUMENT to R.string.question_bank_filter_document,
                    QuestionBankFileFilter.OTHER to R.string.question_bank_filter_other,
                )
                items(typeChips, key = { it.first.name }) { (filter, labelRes) ->
                    FilterChip(
                        selected = state.fileFilter == filter,
                        onClick = {
                            onSelectFileFilter(
                                if (state.fileFilter == filter) QuestionBankFileFilter.ALL else filter,
                            )
                        },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.isFileSearchMode) {
                val files = state.displayedFiles
                if (files.isEmpty()) {
                    EmptyQuestionBankView(
                        message = when (state.tabFilter) {
                            QuestionBankTabFilter.CACHED -> stringResource(R.string.question_bank_empty_cached)
                            QuestionBankTabFilter.FAVORITES -> stringResource(R.string.question_bank_empty_favorites)
                            else -> stringResource(R.string.question_bank_empty_search)
                        },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(files, key = { it.path }) { file ->
                            QuestionBankFileRow(
                                file = file,
                                showCoursePrefix = true,
                                isFavorite = file.path in state.favoriteFiles,
                                isCached = file.path in state.cachedPaths,
                                downloadProgress = state.downloadingProgress[file.path],
                                onClick = { onOpenFile(file) },
                                onToggleFavorite = { onToggleFavoriteFile(file.path) },
                                onOpenExternal = { onOpenExternal(file) },
                                onShare = { onShareFile(file) },
                                onDeleteCache = { onDeleteCachedFile(file.path) },
                            )
                        }
                    }
                }
            } else {
                val courses = state.displayedCourses
                if (courses.isEmpty()) {
                    EmptyQuestionBankView(
                        message = if (state.tabFilter == QuestionBankTabFilter.FAVORITES) {
                            stringResource(R.string.question_bank_empty_favorites)
                        } else {
                            stringResource(R.string.question_bank_empty_search)
                        },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "__contribute_banner__") {
                            ContributeBannerCard(onClick = { showContributeDialog = true })
                        }
                        items(courses, key = { it.name }) { course ->
                            CourseCard(
                                course = course,
                                isFavorite = course.name in state.favoriteCourses,
                                onClick = { onOpenCourse(course.name) },
                                onToggleFavorite = { onToggleFavoriteCourse(course.name) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCacheDialog) {
        CacheManagementDialog(
            cachedFiles = state.cachedFiles,
            totalCacheBytes = state.totalCacheBytes,
            onDeleteFile = onDeleteCachedFile,
            onClearAll = onClearAllCache,
            onDismiss = { showCacheDialog = false },
        )
    }

    if (showAboutDialog) {
        AboutQuestionBankDialog(
            syncedAt = state.catalog?.syncedAt.orEmpty(),
            onOpenContribute = {
                showAboutDialog = false
                onMarkAboutNoticeSeen()
                showContributeDialog = true
            },
            onDismiss = {
                showAboutDialog = false
                onMarkAboutNoticeSeen()
            },
        )
    }

    if (showContributeDialog) {
        ContributeQuestionBankDialog(
            onDismiss = { showContributeDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseCard(
    course: QuestionBankCourse,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val hasTags = course.guideFile != null || course.pdfCount > 0 || course.wordCount > 0 || course.imageCount > 0
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.question_bank_course_summary,
                            course.fileCount,
                            formatFileSize(course.totalSizeBytes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.question_bank_unfavorite else R.string.question_bank_favorite,
                        ),
                        tint = if (isFavorite) Color(0xFFF5A623) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (hasTags) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (course.guideFile != null) {
                        SmallTag(
                            text = stringResource(R.string.question_bank_has_guide),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (course.pdfCount > 0) {
                        SmallTag(
                            text = "PDF ${course.pdfCount}",
                            containerColor = Color(0xFFD93829).copy(alpha = 0.14f),
                            contentColor = Color(0xFFD93829),
                        )
                    }
                    if (course.wordCount > 0) {
                        SmallTag(
                            text = "Word ${course.wordCount}",
                            containerColor = Color(0xFF2B6CB0).copy(alpha = 0.14f),
                            contentColor = Color(0xFF2B6CB0),
                        )
                    }
                    if (course.imageCount > 0) {
                        SmallTag(
                            text = "图片 ${course.imageCount}",
                            containerColor = Color(0xFF2F855A).copy(alpha = 0.14f),
                            contentColor = Color(0xFF2F855A),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmallTag(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun EmptyQuestionBankView(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Outlined.SearchOff,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CacheManagementDialog(
    cachedFiles: List<QuestionBankFile>,
    totalCacheBytes: Long,
    onDeleteFile: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.question_bank_cache_manage)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        R.string.question_bank_cache_total,
                        cachedFiles.size,
                        formatFileSize(totalCacheBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cachedFiles.isEmpty()) {
                    Text(
                        text = stringResource(R.string.question_bank_empty_cached),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(cachedFiles, key = { it.path }) { file ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${file.courseName} · ${formatFileSize(file.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeleteFile(file.path) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.question_bank_delete_cache),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (cachedFiles.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text(
                        stringResource(R.string.question_bank_cache_clear_all),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.question_bank_close))
            }
        },
    )
}

@Composable
private fun AboutQuestionBankDialog(
    syncedAt: String,
    onOpenContribute: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.question_bank_about_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.question_bank_about_repo_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.question_bank_about_warning_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(R.string.question_bank_about_warning_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                if (syncedAt.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.question_bank_synced_at, syncedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(QUESTION_BANK_GITHUB_URL) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text("GitHub", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(QUESTION_BANK_GITEE_URL) } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text("Gitee", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenContribute) {
                Text(stringResource(R.string.question_bank_contribute_menu))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.question_bank_close))
            }
        },
    )
}

@Composable
private fun ContributeBannerCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.question_bank_contribute_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = stringResource(R.string.question_bank_contribute_banner_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
            Text(
                text = stringResource(R.string.question_bank_contribute_banner_action),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ContributeQuestionBankDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val subject = stringResource(R.string.question_bank_contribute_email_subject)
    val body = stringResource(R.string.question_bank_contribute_email_body)

    fun copyEmail(email: String, messageRes: Int = R.string.question_bank_contribute_email_copied) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("email", email))
        val text = if (messageRes == R.string.question_bank_contribute_email_copied) {
            context.getString(messageRes, email)
        } else {
            context.getString(messageRes)
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun sendEmail(email: String) {
        val mailtoUri = Uri.parse(
            "mailto:$email?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}",
        )
        val intent = Intent(Intent.ACTION_SENDTO, mailtoUri)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            copyEmail(email, R.string.question_bank_contribute_no_email_app)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.question_bank_contribute_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = stringResource(R.string.question_bank_contribute_notice),
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }

                ContributeChannelCard(
                    title = stringResource(R.string.question_bank_contribute_repo_section),
                    description = stringResource(R.string.question_bank_contribute_repo_desc),
                    email = QUESTION_BANK_MAINTAINER_EMAIL,
                    onSendEmail = { sendEmail(QUESTION_BANK_MAINTAINER_EMAIL) },
                    onCopyEmail = { copyEmail(QUESTION_BANK_MAINTAINER_EMAIL) },
                    onOpenGitHub = { runCatching { uriHandler.openUri(QUESTION_BANK_GITHUB_URL) } },
                )

                ContributeChannelCard(
                    title = stringResource(R.string.question_bank_contribute_planet_section),
                    description = stringResource(R.string.question_bank_contribute_planet_desc),
                    email = PLANET_MAINTAINER_EMAIL,
                    onSendEmail = { sendEmail(PLANET_MAINTAINER_EMAIL) },
                    onCopyEmail = { copyEmail(PLANET_MAINTAINER_EMAIL) },
                    onOpenGitHub = { runCatching { uriHandler.openUri(PLANET_GITHUB_URL) } },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.question_bank_close))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContributeChannelCard(
    title: String,
    description: String,
    email: String,
    onSendEmail: () -> Unit,
    onCopyEmail: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = email,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onSendEmail,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        stringResource(R.string.question_bank_contribute_send_email),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = onCopyEmail,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        stringResource(R.string.question_bank_contribute_copy_email),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = onOpenGitHub,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("GitHub", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

internal fun fileTypeIcon(type: QuestionBankFileType): ImageVector = when (type) {
    QuestionBankFileType.PDF -> Icons.Outlined.PictureAsPdf
    QuestionBankFileType.WORD -> Icons.Outlined.Description
    QuestionBankFileType.IMAGE -> Icons.Outlined.Image
    QuestionBankFileType.MARKDOWN, QuestionBankFileType.TEXT -> Icons.AutoMirrored.Outlined.MenuBook
    QuestionBankFileType.PPT -> Icons.Outlined.Slideshow
    QuestionBankFileType.EXCEL -> Icons.Outlined.TableChart
    QuestionBankFileType.ARCHIVE -> Icons.Outlined.FolderZip
    QuestionBankFileType.OTHER -> Icons.Outlined.CloudDownload
}

internal fun fileTypeAccentColor(type: QuestionBankFileType): Color = when (type) {
    QuestionBankFileType.PDF -> Color(0xFFD93829)
    QuestionBankFileType.WORD -> Color(0xFF2B6CB0)
    QuestionBankFileType.IMAGE -> Color(0xFF2F855A)
    QuestionBankFileType.MARKDOWN, QuestionBankFileType.TEXT -> Color(0xFF6B46C1)
    QuestionBankFileType.PPT -> Color(0xFFDD6B20)
    QuestionBankFileType.EXCEL -> Color(0xFF25855A)
    QuestionBankFileType.ARCHIVE -> Color(0xFF718096)
    QuestionBankFileType.OTHER -> Color(0xFF4A5568)
}
