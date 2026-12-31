package com.zhelearn.csustplanet.data.questionbank

import android.net.Uri
import kotlinx.serialization.Serializable

internal const val QUESTION_BANK_OWNER = "MedivhTirisfal"
internal const val QUESTION_BANK_REPO = "csust_test_database"
internal const val QUESTION_BANK_BRANCH = "main"
internal const val QUESTION_BANK_GITHUB_URL = "https://github.com/$QUESTION_BANK_OWNER/$QUESTION_BANK_REPO"
internal const val QUESTION_BANK_GITEE_URL = "https://gitee.com/$QUESTION_BANK_OWNER/$QUESTION_BANK_REPO"
internal const val QUESTION_BANK_MAINTAINER_EMAIL = "medivh.grand@qq.com"
internal const val PLANET_MAINTAINER_EMAIL = "developer@zhelearn.com"
internal const val PLANET_GITHUB_URL = "https://github.com/zHElEARN/CSUSTPlanet-Android"

internal enum class QuestionBankMirror(val preferenceValue: String) {
    JsDelivr("jsdelivr"),
    Gitee("gitee"),
    GitHub("github");

    fun rawUrl(
        path: String,
        owner: String = QUESTION_BANK_OWNER,
        repo: String = QUESTION_BANK_REPO,
        branch: String = QUESTION_BANK_BRANCH,
    ): String {
        val encodedPath = path.split("/").joinToString("/") { segment -> Uri.encode(segment) }
        return when (this) {
            JsDelivr -> "https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$encodedPath"
            Gitee -> "https://gitee.com/$owner/$repo/raw/$branch/$encodedPath"
            GitHub -> "https://raw.githubusercontent.com/$owner/$repo/$branch/$encodedPath"
        }
    }

    fun fallbackOrder(): List<QuestionBankMirror> = when (this) {
        JsDelivr -> listOf(JsDelivr, Gitee, GitHub)
        Gitee -> listOf(Gitee, JsDelivr, GitHub)
        GitHub -> listOf(GitHub, JsDelivr, Gitee)
    }
}

internal enum class QuestionBankFileType(val mimeType: String, val canPreviewInApp: Boolean) {
    PDF("application/pdf", true),
    WORD("application/msword", false),
    IMAGE("image/*", true),
    MARKDOWN("text/markdown", true),
    TEXT("text/plain", true),
    PPT("application/vnd.ms-powerpoint", false),
    EXCEL("application/vnd.ms-excel", false),
    ARCHIVE("application/octet-stream", false),
    OTHER("application/octet-stream", false);

    companion object {
        fun fromFileName(name: String): QuestionBankFileType {
            val lower = name.lowercase()
            if (lower == "readme") return MARKDOWN
            val ext = lower.substringAfterLast('.', missingDelimiterValue = "")
            return when (ext) {
                "pdf" -> PDF
                "doc", "docx" -> WORD
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> IMAGE
                "md", "markdown" -> MARKDOWN
                "txt" -> TEXT
                "ppt", "pptx" -> PPT
                "xls", "xlsx" -> EXCEL
                "zip", "rar", "7z" -> ARCHIVE
                else -> OTHER
            }
        }
    }
}

internal enum class QuestionBankFileFilter {
    ALL,
    PDF,
    WORD,
    IMAGE,
    DOCUMENT,
    OTHER;

    fun matches(type: QuestionBankFileType): Boolean = when (this) {
        ALL -> true
        PDF -> type == QuestionBankFileType.PDF
        WORD -> type == QuestionBankFileType.WORD
        IMAGE -> type == QuestionBankFileType.IMAGE
        DOCUMENT -> type == QuestionBankFileType.MARKDOWN || type == QuestionBankFileType.TEXT
        OTHER -> type == QuestionBankFileType.PPT ||
            type == QuestionBankFileType.EXCEL ||
            type == QuestionBankFileType.ARCHIVE ||
            type == QuestionBankFileType.OTHER
    }
}

@Serializable
internal data class QuestionBankSnapshotFile(
    val path: String,
    val size: Long = 0L,
)

@Serializable
internal data class QuestionBankSnapshot(
    val owner: String = QUESTION_BANK_OWNER,
    val repo: String = QUESTION_BANK_REPO,
    val branch: String = QUESTION_BANK_BRANCH,
    val syncedAt: String = "",
    val files: List<QuestionBankSnapshotFile> = emptyList(),
)

internal data class QuestionBankFile(
    val path: String,
    val name: String,
    val courseName: String,
    val relativeDir: String,
    val sizeBytes: Long,
    val fileType: QuestionBankFileType,
    val isGuideFile: Boolean,
) {
    val mimeType: String
        get() = when (name.substringAfterLast('.', "").lowercase()) {
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "zip" -> "application/zip"
            else -> fileType.mimeType
        }
}

internal data class QuestionBankCourse(
    val name: String,
    val files: List<QuestionBankFile>,
    val guideFile: QuestionBankFile?,
    val totalSizeBytes: Long,
) {
    val fileCount: Int get() = files.size
    val pdfCount: Int get() = files.count { it.fileType == QuestionBankFileType.PDF }
    val wordCount: Int get() = files.count { it.fileType == QuestionBankFileType.WORD }
    val imageCount: Int get() = files.count { it.fileType == QuestionBankFileType.IMAGE }
}

internal data class QuestionBankCatalog(
    val owner: String,
    val repo: String,
    val branch: String,
    val syncedAt: String,
    val courses: List<QuestionBankCourse>,
    val allFiles: List<QuestionBankFile>,
    val rootReadmePath: String?,
)

internal data class QuestionBankPreferences(
    val mirror: QuestionBankMirror = QuestionBankMirror.JsDelivr,
    val favoriteCourses: Set<String> = emptySet(),
    val favoriteFiles: Set<String> = emptySet(),
    val hasSeenAboutNotice: Boolean = false,
)

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    val mb = kb / 1024.0
    if (mb < 1.0) return "%.1f KB".format(kb)
    return "%.2f MB".format(mb)
}

private val htmlBreakRegex = Regex("""(?i)\s*<br\s*/?>\s*""")
private val listItemRegex = Regex("""^\s*(?:[-*+]|\d+\.)\s+.*""")
private val headingRegex = Regex("""^\s*#{1,6}\s+.*""")
private val spaceAfterCjkPunctRegex = Regex("""([，。！？；：、（）【】《》])\s+""")
private val spaceBeforeCjkPunctRegex = Regex("""\s+([，。！？；：、）】》])""")
private val multiBlankLinesRegex = Regex("""\n{3,}""")

internal fun normalizeMarkdownForDisplay(raw: String): String {
    val unified = raw
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace(htmlBreakRegex, "\n")

    val rawLines = unified.split("\n")
    val cleanedLines = ArrayList<String>(rawLines.size)
    var inCodeFence = false

    for (line in rawLines) {
        val trimmedStart = line.trimStart()
        if (trimmedStart.startsWith("```")) {
            inCodeFence = !inCodeFence
            cleanedLines.add(line.trimEnd())
            continue
        }
        if (inCodeFence) {
            cleanedLines.add(line)
            continue
        }

        val isList = listItemRegex.matches(line)
        var cleaned = if (isList) line.trimEnd() else line.trim()
        if (cleaned.isNotEmpty()) {
            cleaned = spaceAfterCjkPunctRegex.replace(cleaned, "$1")
            cleaned = spaceBeforeCjkPunctRegex.replace(cleaned, "$1")
        }
        cleanedLines.add(cleaned)
    }

    val result = StringBuilder()
    inCodeFence = false
    for (i in cleanedLines.indices) {
        val line = cleanedLines[i]
        if (line.trimStart().startsWith("```")) {
            inCodeFence = !inCodeFence
            result.append(line)
        } else if (inCodeFence) {
            result.append(line)
        } else {
            val next = cleanedLines.getOrNull(i + 1)
            val isPlainLine = line.isNotEmpty() &&
                !headingRegex.matches(line) &&
                !listItemRegex.matches(line) &&
                !line.startsWith(">")
            val nextIsPlainLine = !next.isNullOrEmpty() &&
                !headingRegex.matches(next) &&
                !listItemRegex.matches(next) &&
                !next.startsWith(">") &&
                !next.startsWith("```")
            result.append(line)
            if (isPlainLine && nextIsPlainLine) {
                // Use Markdown hard line break so Chinese single-newline notes don't collapse into "。 ".
                result.append("  ")
            }
        }
        if (i < cleanedLines.lastIndex) {
            result.append('\n')
        }
    }

    return multiBlankLinesRegex.replace(result.toString(), "\n\n").trim()
}

