package com.zhelearn.csustplanet.ui.features.questionbank

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mikepenz.markdown.m3.Markdown
import com.zhelearn.csustplanet.R
import com.zhelearn.csustplanet.data.questionbank.QuestionBankFileType
import com.zhelearn.csustplanet.data.questionbank.QuestionBankMirror
import com.zhelearn.csustplanet.data.questionbank.QuestionBankRepository
import com.zhelearn.csustplanet.data.questionbank.normalizeMarkdownForDisplay
import com.zhelearn.csustplanet.ui.components.ErrorMessage
import com.zhelearn.csustplanet.ui.components.PageTopAppBar
import com.zhelearn.csustplanet.ui.components.SnackbarMessage
import com.zhelearn.csustplanet.ui.components.appMarkdownTypography
import com.zhelearn.csustplanet.ui.components.centeredContentWidth
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
internal fun QuestionBankFileViewerScreen(
    filePath: String,
    fileName: String,
    fileType: QuestionBankFileType,
    mirror: QuestionBankMirror,
    repository: QuestionBankRepository,
    snackbarMessage: ErrorMessage?,
    onClearSnackbar: () -> Unit,
    onBack: () -> Unit,
    onOpenExternal: (File) -> Unit,
    onShareFile: (File) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessage(snackbarHostState, snackbarMessage, onClearSnackbar)

    var localFile by remember(filePath) { mutableStateOf(repository.getCachedFile(filePath)) }
    var textContent by remember(filePath) { mutableStateOf<String?>(null) }
    var downloadProgress by remember(filePath) { mutableFloatStateOf(0f) }
    var isLoading by remember(filePath) { mutableStateOf(localFile == null || fileType == QuestionBankFileType.MARKDOWN || fileType == QuestionBankFileType.TEXT) }
    var hasError by remember(filePath) { mutableStateOf(false) }
    var retryKey by remember(filePath) { mutableIntStateOf(0) }

    LaunchedEffect(filePath, mirror, retryKey) {
        isLoading = true
        hasError = false
        try {
            val file = repository.downloadFile(
                repoPath = filePath,
                preferredMirror = mirror,
                onProgress = { downloadProgress = it },
            )
            localFile = file
            if (fileType == QuestionBankFileType.MARKDOWN || fileType == QuestionBankFileType.TEXT) {
                textContent = repository.readTextContent(filePath, mirror)
            }
            isLoading = false
        } catch (_: Exception) {
            hasError = true
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            PageTopAppBar(
                title = fileName,
                onBack = onBack,
                actions = {
                    val readyFile = localFile
                    if (readyFile != null) {
                        IconButton(onClick = { onShareFile(readyFile) }) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.question_bank_share_file),
                            )
                        }
                        IconButton(onClick = { onOpenExternal(readyFile) }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = stringResource(R.string.question_bank_open_external),
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (downloadProgress > 0f) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(0.7f),
                            )
                        } else {
                            CircularProgressIndicator()
                        }
                        Text(
                            text = stringResource(R.string.question_bank_downloading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                hasError -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.question_bank_download_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Button(onClick = { retryKey++ }) {
                            Text(stringResource(R.string.question_bank_retry))
                        }
                    }
                }
                localFile != null -> {
                    val file = localFile!!
                    when (fileType) {
                        QuestionBankFileType.IMAGE -> ZoomableImageViewer(file = file)
                        QuestionBankFileType.PDF -> NativePdfViewer(
                            file = file,
                            onOpenExternal = { onOpenExternal(file) },
                        )
                        QuestionBankFileType.MARKDOWN -> {
                            val formattedMarkdown = remember(textContent) {
                                normalizeMarkdownForDisplay(textContent.orEmpty())
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .centeredContentWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            ) {
                                Markdown(
                                    content = formattedMarkdown,
                                    typography = appMarkdownTypography(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        QuestionBankFileType.TEXT -> {
                            SelectionContainer {
                                Text(
                                    text = textContent.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .centeredContentWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(16.dp),
                                )
                            }
                        }
                        else -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Button(onClick = { onOpenExternal(file) }) {
                                    Text(stringResource(R.string.question_bank_open_external))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImageViewer(file: File) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1f) {
                        Offset(offset.x + pan.x, offset.y + pan.y)
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(file).build(),
            contentDescription = file.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}

@Composable
private fun NativePdfViewer(
    file: File,
    onOpenExternal: () -> Unit,
) {
    val rendererHolder = remember(file) {
        runCatching {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(descriptor)
            PdfRendererHolder(descriptor, renderer)
        }.getOrNull()
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            rendererHolder?.close()
        }
    }

    if (rendererHolder == null || rendererHolder.pageCount <= 0) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.question_bank_pdf_load_error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(
                onClick = onOpenExternal,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Text(stringResource(R.string.question_bank_open_external))
            }
        }
        return
    }

    val listState = rememberLazyListState()
    val currentPage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, rendererHolder.pageCount) }
    }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (zoomScale * zoom).coerceIn(1f, 3f)
                        zoomScale = next
                        panOffsetX = if (next > 1f) {
                            (panOffsetX + pan.x).coerceIn(-600f, 600f)
                        } else {
                            0f
                        }
                    }
                }
                .graphicsLayer(
                    scaleX = zoomScale,
                    scaleY = zoomScale,
                    translationX = panOffsetX,
                ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(rendererHolder.pageCount, key = { it }) { pageIndex ->
                PdfPageItem(rendererHolder = rendererHolder, pageIndex = pageIndex)
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
            tonalElevation = 4.dp,
        ) {
            Text(
                text = stringResource(
                    R.string.question_bank_pdf_page_indicator,
                    currentPage,
                    rendererHolder.pageCount,
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
    }
}

@Composable
private fun PdfPageItem(
    rendererHolder: PdfRendererHolder,
    pageIndex: Int,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, rendererHolder, pageIndex) {
        value = rendererHolder.renderPage(pageIndex)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        shadowElevation = 2.dp,
    ) {
        val rendered = bitmap
        if (rendered != null) {
            Image(
                bitmap = rendered.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(rendered.width.toFloat() / rendered.height.toFloat()),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.707f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

private class PdfRendererHolder(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) {
    private val mutex = Mutex()
    val pageCount: Int = renderer.pageCount

    suspend fun renderPage(index: Int): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                renderer.openPage(index).use { page ->
                    val targetWidth = 1440
                    val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                    val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(AndroidColor.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }.getOrNull()
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }
}
