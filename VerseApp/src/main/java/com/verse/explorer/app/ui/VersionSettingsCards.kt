package com.verse.explorer.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.ui.theme.cardColor
import com.verse.explorer.app.ui.theme.onCardColor
import com.verse.explorer.core.config.GameConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 版本资源目录子页：列出并管理该版本的一类资源目录（材质包 / 光影包 / 存档）。
 * 未开版本隔离时取游戏根目录下的同名目录，与启动时实际使用的目录一致。
 *
 * 「管理版本」页的概览与配置已收编到共享层（`VerseUI` 的 `VerseVersionSettingsPage`），
 * 这里只保留仍由 Android 侧注入的子页内容。
 */
@Composable
internal fun VersionFolderTab(
    versionId: String,
    subDir: String,
    isolateGameDir: Boolean,
    title: String,
    importLabel: String,
    /** 存档以目录为单位：导入 zip 时解压成子目录 */
    importAsFolder: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var showFolderBrowser by remember { mutableStateOf(false) }

    val dir = remember(versionId, subDir, isolateGameDir) {
        val gameDir = GameConfig.getGameDir(context)
        val base = if (isolateGameDir) File(GameConfig.getVersionsDir(gameDir), versionId) else gameDir
        File(base, subDir).apply { mkdirs() }
    }

    LaunchedEffect(dir, reloadTick) {
        loading = true
        entries = withContext(Dispatchers.IO) {
            dir.listFiles()
                ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                ?: emptyList()
        }
        loading = false
    }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) { queryDisplayName(context, uri) }
            runCatching {
                withContext(Dispatchers.IO) {
                    if (importAsFolder && name.endsWith(".zip", ignoreCase = true)) {
                        val target = File(dir, name.dropLast(4))
                        context.contentResolver.openInputStream(uri)?.use { unzipInto(it, target) }
                            ?: error("无法读取所选文件")
                    } else {
                        File(dir, name).outputStream().use { out ->
                            context.contentResolver.openInputStream(uri)?.use { it.copyTo(out) }
                                ?: error("无法读取所选文件")
                        }
                    }
                }
            }.onSuccess {
                toast(context, "已导入 $name")
            }.onFailure {
                toast(context, "导入失败：${it.message ?: "未知错误"}")
            }
            reloadTick++
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = "$title（${entries.size} 项）",
                style = MaterialTheme.typography.labelMedium,
                color = VerseColors.PcTextMuted
            )
            PcButton(
                text = "打开文件夹",
                // 游戏目录在 Android/data 或应用内部目录下，系统/第三方文件管理器无权访问，
                // 这里直接用应用内浏览窗口展示目录内容（与其他安卓启动器一致）
                onClick = { showFolderBrowser = true },
                variant = PcButtonVariant.OUTLINE
            )
            PcButton(
                text = importLabel,
                onClick = { importPicker.launch("*/*") },
                variant = PcButtonVariant.OUTLINE
            )
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RoseLoader(modifier = Modifier.size(28.dp), size = 28.dp, color = VerseColors.PcAccent)
            }

            entries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("该目录下暂无$title", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(entries, key = { it.absolutePath }) { entry ->
                    FolderEntryRow(entry = entry, onDelete = { pendingDelete = entry })
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = cardColor(),
            titleContentColor = onCardColor(),
            shape = MaterialTheme.shapes.large,
            title = { Text("删除$title", style = MaterialTheme.typography.titleLarge) },
            text = { Text("确定要删除「${target.name}」吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching { target.deleteRecursively() }
                        pendingDelete = null
                        reloadTick++
                    }
                ) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }

    if (showFolderBrowser) {
        FolderBrowserDialog(title = title, startDir = dir, onDismiss = { showFolderBrowser = false })
    }
}
