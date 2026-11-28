package com.verse.explorer.ios

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.theme.VerseColors
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import kotlinx.cinterop.toKString
import platform.Foundation.NSFileManager
import platform.UIKit.UIPasteboard
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.getenv

/** 崩溃分析摘要：原因 / 异常 / 原始片段 */
private data class CrashSummary(
    val found: Boolean,
    val reason: String?,
    val exception: String?,
    val block: String,
    val source: String
)

/**
 * 崩溃分析页：从 latestlog.txt / latestlog.old.txt（以及游戏目录 crash-reports）里提取崩溃段，
 * 顶部直接给出原因与异常行，下面保留原始堆栈，便于在设备上定位启动失败。
 */
@Composable
internal fun IosCrashView() {
    var source by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<CrashSummary?>(null) }
    var copiedTip by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(source, refreshKey) {
        copiedTip = null
        summary = readCrashSummary(showOld = source == 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (source == 1) "上次启动崩溃分析" else "最近启动崩溃分析",
                color = VerseColors.PcTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (source == 1) "看当前" else "看上次",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { source = if (source == 1) 0 else 1 }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Text(
                "重新分析",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { refreshKey++ }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "分享日志",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { com.verse.explorer.app.ui.host.VerseLanProvider.service?.shareLog() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(10.dp))

        val data = summary
        if (data == null) {
            Text("正在读取日志…", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            return@Column
        }

        if (!data.found) {
            PcCard(title = "未检测到崩溃记录") {
                Text(
                    "当前日志中没有崩溃特征（Crash Report / Exception / OutOfMemory）。" +
                        "如果游戏刚异常退出，可切换到「看上次」查看上一份日志。",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "日志来源：${data.source}",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            return@Column
        }

        PcCard(title = "崩溃原因") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = VerseColors.PcRed.copy(alpha = 0.12f)
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        data.reason ?: "日志中包含崩溃特征，但未找到 Description 行",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcRed
                    )
                    data.exception?.let { line ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            line,
                            fontSize = 11.sp,
                            color = VerseColors.PcTextSecondary,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PcButton(
                    text = "复制分析结果",
                    onClick = {
                        val text = buildString {
                            appendLine("崩溃原因：${data.reason ?: "未知"}")
                            data.exception?.let { appendLine(it) }
                            appendLine("----")
                            appendLine(data.block)
                        }
                        UIPasteboard.generalPasteboard.string = text
                        copiedTip = "已复制到剪贴板"
                    },
                    variant = PcButtonVariant.PRIMARY
                )
                PcButton(
                    text = "复制原始日志",
                    onClick = {
                        UIPasteboard.generalPasteboard.string = data.block
                        copiedTip = "原始日志已复制"
                    },
                    variant = PcButtonVariant.OUTLINE
                )
            }
            copiedTip?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcGreen)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "日志来源：${data.source}",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "崩溃详情",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = VerseColors.PcTextSecondary
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(10.dp),
            color = VerseColors.PcBgCard
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                items(data.block.lines()) { line ->
                    Text(
                        line,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = when {
                            line.contains("Exception", true) || line.contains("Error", true) ->
                                VerseColors.PcRed
                            line.startsWith("at ") -> VerseColors.PcTextMuted
                            else -> VerseColors.PcTextSecondary
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun readCrashSummary(showOld: Boolean): CrashSummary {
    val home = getenv("AME_HOME")?.toKString() ?: return CrashSummary(
        found = false, reason = null, exception = null, block = "", source = "未找到运行目录"
    )
    val fileName = if (showOld) "latestlog.old.txt" else "latestlog.txt"
    val text = readTailTextCompat("$home/$fileName")
    val sourceLabel = fileName

    // 优先使用游戏自己生成的 crash-reports 文本（如果存在）
    val crashText = readLatestCrashReport()
    if (crashText != null) {
        return summarize(crashText, "crash-reports/${latestCrashName()}")
    }
    if (text.isBlank()) {
        return CrashSummary(false, null, null, "", sourceLabel)
    }
    return summarize(text, sourceLabel)
}

@OptIn(ExperimentalForeignApi::class)
private fun summarize(text: String, source: String): CrashSummary {
    val lines = text.lines()
    val marker = lines.indexOfFirst {
        it.contains("Minecraft Crash Report", ignoreCase = true) ||
            it.trim().startsWith("---- ") ||
            it.contains("Exception in thread", ignoreCase = true)
    }
    val descriptionIndex = lines.indexOfFirst { it.contains("Description:", ignoreCase = true) }
    val reason = if (descriptionIndex >= 0) lines[descriptionIndex].trim() else null
    val exception = lines.lastOrNull {
        val trimmed = it.trim()
        trimmed.startsWith("java.") ||
            trimmed.startsWith("net.minecraft") ||
            trimmed.contains("OutOfMemoryError") ||
            trimmed.contains("Exception in thread")
    }?.trim()
    val found = marker >= 0 || reason != null || exception != null
    val block = if (marker >= 0) {
        lines.drop(marker).take(200).joinToString("\n")
    } else {
        lines.takeLast(120).joinToString("\n")
    }
    return CrashSummary(found, reason, exception, block, source)
}

@OptIn(ExperimentalForeignApi::class)
private fun readLatestCrashReport(): String? {
    val gameDir = getenv("GAME_DIR")?.toKString() ?: return null
    val dir = "$gameDir/crash-reports"
    val files = NSFileManager.defaultManager.contentsOfDirectoryAtPath(dir, null) as? List<*>
        ?: return null
    val latest = files.filterIsInstance<String>()
        .filter { it.endsWith(".txt") }
        .sortedDescending()
        .firstOrNull() ?: return null
    val content = readTailTextCompat("$dir/$latest")
    return content.ifBlank { null }
}

@OptIn(ExperimentalForeignApi::class)
private fun latestCrashName(): String {
    val gameDir = getenv("GAME_DIR")?.toKString() ?: return "latest"
    val dir = "$gameDir/crash-reports"
    val files = NSFileManager.defaultManager.contentsOfDirectoryAtPath(dir, null) as? List<*>
        ?: return "latest"
    return files.filterIsInstance<String>()
        .filter { it.endsWith(".txt") }
        .sortedDescending()
        .firstOrNull() ?: "latest"
}

/** 读取文件尾部（最多 512KB），与运行日志页保持一致 */
@OptIn(ExperimentalForeignApi::class)
private fun readTailTextCompat(path: String): String {
    val file = fopen(path, "r") ?: return ""
    return try {
        fseek(file, 0, SEEK_END)
        val size = ftell(file)
        val start = if (size > 512L * 1024L) size - 512L * 1024L else 0L
        fseek(file, start, SEEK_SET)
        val buffer = ByteArray(64 * 1024)
        val builder = StringBuilder()
        while (true) {
            val read = fread(buffer.refTo(0), 1uL, buffer.size.toULong(), file).toInt()
            if (read <= 0) break
            builder.append(buffer.decodeToString(0, read))
        }
        builder.toString()
    } finally {
        fclose(file)
    }
}
