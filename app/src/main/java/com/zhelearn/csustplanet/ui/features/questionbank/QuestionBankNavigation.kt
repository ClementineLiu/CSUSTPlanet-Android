package com.zhelearn.csustplanet.ui.features.questionbank

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.zhelearn.csustplanet.FeatureChildRoute
import com.zhelearn.csustplanet.R
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFile
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFileType
import com.zhelearn.csustplanet.data.questionbank.QuestionBankRepository
import java.io.File
import kotlinx.serialization.Serializable

@Serializable
internal data object QuestionBankRoute : NavKey

@Serializable
internal data class QuestionBankCourseRoute(val courseName: String) : FeatureChildRoute {
    override val featureRoot: NavKey get() = QuestionBankRoute
}

@Serializable
internal data class QuestionBankViewerRoute(
    val filePath: String,
    val fileName: String,
    val mimeType: String,
    val fileTypeName: String,
) : FeatureChildRoute {
    override val featureRoot: NavKey get() = QuestionBankRoute
}

internal fun EntryProviderScope<NavKey>.questionBankEntries(
    repository: QuestionBankRepository,
    backStack: MutableList<NavKey>,
    onBack: () -> Unit,
) {
    entry<QuestionBankRoute> {
        val model = viewModel { QuestionBankViewModel(repository) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current

        QuestionBankScreen(
            state = state,
            onBack = onBack,
            onSync = model::syncCatalog,
            onSelectMirror = model::selectMirror,
            onSearchQueryChange = model::updateSearchQuery,
            onSelectTabFilter = model::selectTabFilter,
            onSelectFileFilter = model::selectFileFilter,
            onToggleFavoriteCourse = model::toggleFavoriteCourse,
            onToggleFavoriteFile = model::toggleFavoriteFile,
            onOpenCourse = { courseName ->
                backStack.add(QuestionBankCourseRoute(courseName))
            },
            onOpenFile = { file ->
                handleOpenFile(
                    context = context,
                    repository = repository,
                    model = model,
                    file = file,
                    onOpenInApp = { backStack.add(file.toViewerRoute()) },
                )
            },
            onOpenExternal = { file ->
                model.downloadAndExecute(file) { localFile ->
                    openFileExternally(context, repository, localFile, file.mimeType)
                }
            },
            onShareFile = { file ->
                model.downloadAndExecute(file) { localFile ->
                    shareLocalFile(context, repository, localFile, file.mimeType)
                }
            },
            onDeleteCachedFile = model::deleteCachedFile,
            onClearAllCache = model::clearAllCache,
            onMarkAboutNoticeSeen = model::markAboutNoticeSeen,
            onClearSnackbar = model::clearSnackbar,
        )
    }

    entry<QuestionBankCourseRoute> { route ->
        val model = viewModel { QuestionBankViewModel(repository) }
        val state by model.state.collectAsStateWithLifecycle()
        val context = LocalContext.current

        CourseDetailScreen(
            courseName = route.courseName,
            state = state,
            onBack = onBack,
            onLoadGuide = { force -> model.loadCourseGuide(route.courseName, force) },
            onToggleFavoriteCourse = { model.toggleFavoriteCourse(route.courseName) },
            onToggleFavoriteFile = model::toggleFavoriteFile,
            onOpenFile = { file ->
                handleOpenFile(
                    context = context,
                    repository = repository,
                    model = model,
                    file = file,
                    onOpenInApp = { backStack.add(file.toViewerRoute()) },
                )
            },
            onOpenExternal = { file ->
                model.downloadAndExecute(file) { localFile ->
                    openFileExternally(context, repository, localFile, file.mimeType)
                }
            },
            onShareFile = { file ->
                model.downloadAndExecute(file) { localFile ->
                    shareLocalFile(context, repository, localFile, file.mimeType)
                }
            },
            onDeleteCachedFile = model::deleteCachedFile,
            onClearSnackbar = model::clearSnackbar,
        )
    }

    entry<QuestionBankViewerRoute> { route ->
        val fileType = QuestionBankFileType.entries.firstOrNull { it.name == route.fileTypeName }
            ?: QuestionBankFileType.OTHER
        val context = LocalContext.current
        val model = viewModel { QuestionBankViewModel(repository) }
        val state by model.state.collectAsStateWithLifecycle()

        QuestionBankFileViewerScreen(
            filePath = route.filePath,
            fileName = route.fileName,
            fileType = fileType,
            mirror = state.mirror,
            repository = repository,
            snackbarMessage = state.snackbarMessage,
            onClearSnackbar = model::clearSnackbar,
            onBack = onBack,
            onOpenExternal = { localFile ->
                openFileExternally(context, repository, localFile, route.mimeType)
            },
            onShareFile = { localFile ->
                shareLocalFile(context, repository, localFile, route.mimeType)
            },
        )
    }
}

private fun QuestionBankFile.toViewerRoute(): QuestionBankViewerRoute =
    QuestionBankViewerRoute(
        filePath = path,
        fileName = name,
        mimeType = mimeType,
        fileTypeName = fileType.name,
    )

private fun handleOpenFile(
    context: Context,
    repository: QuestionBankRepository,
    model: QuestionBankViewModel,
    file: QuestionBankFile,
    onOpenInApp: () -> Unit,
) {
    if (file.fileType.canPreviewInApp) {
        onOpenInApp()
    } else {
        model.downloadAndExecute(file) { localFile ->
            openFileExternally(context, repository, localFile, file.mimeType)
        }
    }
}

internal fun openFileExternally(
    context: Context,
    repository: QuestionBankRepository,
    localFile: File,
    mimeType: String,
) {
    val uri = repository.getShareUri(localFile)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val hasHandler = context.packageManager
        .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        .isNotEmpty()
    if (!hasHandler) {
        Toast.makeText(context, R.string.question_bank_no_external_app, Toast.LENGTH_LONG).show()
        return
    }
    try {
        context.startActivity(Intent.createChooser(intent, localFile.name))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.question_bank_no_external_app, Toast.LENGTH_LONG).show()
    }
}

internal fun shareLocalFile(
    context: Context,
    repository: QuestionBankRepository,
    localFile: File,
    mimeType: String,
) {
    val uri = repository.getShareUri(localFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, localFile.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, localFile.name))
    }
}
