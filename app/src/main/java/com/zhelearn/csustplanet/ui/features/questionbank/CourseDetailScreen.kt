package com.zhelearn.csustplanet.ui.features.questionbank

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.m3.Markdown
import com.zhelearn.csustplanet.R
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFile
import com.zhelearn.csustplanet.data.questionbank.formatFileSize
import com.zhelearn.csustplanet.data.questionbank.normalizeMarkdownForDisplay
import com.zhelearn.csustplanet.ui.components.PageTopAppBar
import com.zhelearn.csustplanet.ui.components.SnackbarMessage
import com.zhelearn.csustplanet.ui.components.appMarkdownTypography
import com.zhelearn.csustplanet.ui.components.centeredContentWidth

@Composable
internal fun CourseDetailScreen(
    courseName: String,
    state: QuestionBankUiState,
    onBack: () -> Unit,
    onLoadGuide: (Boolean) -> Unit,
    onToggleFavoriteCourse: () -> Unit,
    onToggleFavoriteFile: (String) -> Unit,
    onOpenFile: (QuestionBankFile) -> Unit,
    onOpenExternal: (QuestionBankFile) -> Unit,
    onShareFile: (QuestionBankFile) -> Unit,
    onDeleteCachedFile: (String) -> Unit,
    onClearSnackbar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessage(snackbarHostState, state.snackbarMessage, onClearSnackbar)

    val course = state.courseByName(courseName)
    val isCourseFavorite = courseName in state.favoriteCourses
    val guideState = state.guideStates[courseName]
    var guideExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(courseName, course?.guideFile?.path) {
        if (course?.guideFile != null) {
            onLoadGuide(false)
        }
    }

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = courseName,
                subtitle = course?.let {
                    stringResource(
                        R.string.question_bank_course_summary,
                        it.fileCount,
                        formatFileSize(it.totalSizeBytes),
                    )
                },
                onBack = onBack,
                actions = {
                    IconButton(onClick = onToggleFavoriteCourse) {
                        Icon(
                            imageVector = if (isCourseFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = stringResource(
                                if (isCourseFavorite) R.string.question_bank_unfavorite else R.string.question_bank_favorite,
                            ),
                            tint = if (isCourseFavorite) Color(0xFFF5A623) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (course == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val groupedFiles = remember(course.files) {
            course.files
                .filterNot { it.isGuideFile }
                .groupBy { it.relativeDir }
                .toList()
                .sortedBy { it.first }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .centeredContentWidth(),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (course.guideFile != null) {
                item(key = "__guide__") {
                    CourseGuideCard(
                        guideState = guideState,
                        expanded = guideExpanded,
                        onToggleExpanded = { guideExpanded = !guideExpanded },
                        onRetry = { onLoadGuide(true) },
                    )
                }
            }

            groupedFiles.forEach { (dirName, files) ->
                item(key = "header_$dirName") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = dirName.ifBlank { stringResource(R.string.question_bank_root_dir) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "(${files.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(files, key = { it.path }) { file ->
                    QuestionBankFileRow(
                        file = file,
                        showCoursePrefix = false,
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
    }
}

@Composable
private fun CourseGuideCard(
    guideState: GuideLoadState?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.question_bank_guide_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    when {
                        guideState == null || guideState.isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = stringResource(R.string.question_bank_guide_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        guideState.hasError -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.question_bank_guide_error),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onRetry) {
                                    Text(stringResource(R.string.question_bank_retry))
                                }
                            }
                        }
                        !guideState.content.isNullOrBlank() -> {
                            val formattedGuide = remember(guideState.content) {
                                normalizeMarkdownForDisplay(guideState.content)
                            }
                            Markdown(
                                content = formattedGuide,
                                typography = appMarkdownTypography(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuestionBankFileRow(
    file: QuestionBankFile,
    showCoursePrefix: Boolean,
    isFavorite: Boolean,
    isCached: Boolean,
    downloadProgress: Float?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDeleteCache: () -> Unit,
) {
    val accent = fileTypeAccentColor(file.fileType)
    val shape = RoundedCornerShape(14.dp)
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = downloadProgress == null, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = fileTypeIcon(file.fileType),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val subtitle = buildString {
                            if (showCoursePrefix) {
                                append(file.courseName)
                                append(" · ")
                            }
                            append(formatFileSize(file.sizeBytes))
                        }
                        Text(
                            text = subtitle,
                            modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isCached) {
                            SmallTag(
                                text = stringResource(R.string.question_bank_cached_tag),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.question_bank_unfavorite else R.string.question_bank_favorite,
                        ),
                        tint = if (isFavorite) Color(0xFFF5A623) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.question_bank_more),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.question_bank_open_external)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenExternal()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.question_bank_share_file)) },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            },
                        )
                        if (isCached) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.question_bank_delete_cache)) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteCache()
                                },
                            )
                        }
                    }
                }
            }

            if (downloadProgress != null) {
                if (downloadProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                    )
                }
            }
        }
    }
}
