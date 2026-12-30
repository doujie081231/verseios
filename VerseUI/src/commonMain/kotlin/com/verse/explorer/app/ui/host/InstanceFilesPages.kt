package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.MarqueeText
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.pcTextFieldColors
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 实例资源目录页（材质包 / 光影包，以及后续的模组与数据包共用）：
 * 顶部计数 +「打开文件夹」+ 导入，列表行带删除；数据与文件操作全部走
 * [VerseInstanceFilesProvider]（folder 决定目录与是否解包导入）。
 */
@Composable
fun VersionFolderPage(
    versionId: String,
    folder: String,
    title: String,
    importLabel: String = "",
    modifier: Modifier = Modifier
) {
    val service = VerseInstanceFilesProvider.service
    var state by remember(folder) { mutableStateOf(VerseInstanceFilesUi(loading = true)) }
    var tick by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<VerseInstanceFileUi?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(versionId, folder, tick) {
        val cancel = service?.observe(versionId, folder) { state = it } ?: {}
        service?.refresh(versionId, folder)
        onDispose { cancel() }
    }

    val label = importLabel.ifBlank {
        service?.importLabel(folder)?.takeIf { it.isNotBlank() } ?: "导入$title"
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = "$title（${state.files.size} 项）",
                style = MaterialTheme.typography.labelMedium,
                color = VerseColors.PcTextMuted
            )
            PcButton(
                text = "打开文件夹",
                // 游戏目录在 Android/data 或应用内部目录下，系统/第三方文件管理器无权访问，
                // 这里直接用应用内浏览窗口展示目录内容（与其他安卓启动器一致）
                onClick = { service?.openFolder(versionId, folder) },
                variant = PcButtonVariant.OUTLINE
            )
            PcButton(
                text = label,
                onClick = {
                    service?.importFiles(versionId, folder) { _, text ->
                        message = text
                        tick++
                    } ?: run { message = "当前平台暂不支持导入" }
                },
                variant = PcButtonVariant.OUTLINE
            )
        }

        message?.let {
            Text(it, fontSize = 11.sp, color = VerseColors.PcTextMuted, modifier = Modifier.padding(bottom = 6.dp))
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RoseLoader(modifier = Modifier.size(28.dp), size = 28.dp, color = VerseColors.PcAccent)
            }

            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(state.error ?: "", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            }

            state.files.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("该目录下暂无$title", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(state.files, key = { it.name }) { file ->
                    InstanceFileRow(
                        file = file,
                        canToggle = service?.supportsToggle(folder) == true,
                        onToggle = { enabled ->
                            service?.toggleFile(versionId, folder, file.name, enabled) { _, text ->
                                message = text
                                tick++
                            }
                        },
                        onDelete = { pendingDelete = file }
                    )
                }
            }
        }
    }

    pendingDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = VerseColors.PcBgSecondary,
            title = { Text("删除$title", color = VerseColors.PcTextPrimary) },
            text = {
                Text(
                    "确定要删除「${file.name}」吗？此操作不可撤销。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    service?.deleteFile(versionId, folder, file.name) { _, text ->
                        message = text
                        tick++
                    }
                }) { Text("删除", color = VerseColors.PcRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            }
        )
    }
}

/** 目录行：图标 + 名称 + 大小（+ 可选启停开关）+ 删除 */
@Composable
private fun InstanceFileRow(
    file: VerseInstanceFileUi,
    canToggle: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.InsertDriveFile,
                contentDescription = null,
                tint = VerseColors.PcTextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                MarqueeText(text = file.name, style = MaterialTheme.typography.bodyMedium)
                if (file.metaText.isNotBlank() || file.sizeText.isNotBlank()) {
                    Text(
                        text = listOf(file.metaText, file.sizeText).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 10.sp,
                        color = VerseColors.PcTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (canToggle) {
                Text(
                    text = if (file.enabled) "已启用" else "已停用",
                    fontSize = 11.sp,
                    color = if (file.enabled) VerseColors.PcGreen else VerseColors.PcTextMuted,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clickableNoRipple { onToggle(!file.enabled) }
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "删除",
                    tint = VerseColors.PcOrange,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** 简单的点击包装（不带水波纹，避免和 Card 的边框冲突） */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/**
 * 存档页：存档列表（备份 / 导出 / 改名 / 删除）+ 备份记录（恢复 / 删除）+ 导入。
 * 体积与时间文案由平台格式化好再传入（两端一致）。
 */
@Composable
fun WorldsPage(
    versionId: String,
    modifier: Modifier = Modifier,
    /** 存档图标（平台提供）；null 时用统一占位图标 */
    worldIcon: (@Composable (VerseWorldUi) -> Unit)? = null
) {
    val service = VerseWorldsProvider.service
    var state by remember(versionId) { mutableStateOf(VerseWorldsUi(loading = true)) }
    var showBackups by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRename by remember { mutableStateOf<VerseWorldUi?>(null) }
    var pendingDeleteWorld by remember { mutableStateOf<VerseWorldUi?>(null) }
    var pendingRestore by remember { mutableStateOf<VerseWorldBackupUi?>(null) }
    var pendingDeleteBackup by remember { mutableStateOf<VerseWorldBackupUi?>(null) }

    DisposableEffect(versionId, tick) {
        val cancel = service?.observe(versionId) { state = it } ?: {}
        onDispose { cancel() }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = if (showBackups) "备份记录（${state.backups.size} 个）" else "存档（${state.worlds.size} 个）",
                style = MaterialTheme.typography.labelMedium,
                color = VerseColors.PcTextMuted
            )
            PcButton(
                text = if (showBackups) "返回存档" else "备份记录",
                onClick = { showBackups = !showBackups },
                variant = PcButtonVariant.OUTLINE
            )
            if (!showBackups) {
                PcButton(
                    text = "导入存档",
                    onClick = {
                        service?.importWorld(versionId) { _, text ->
                            message = text
                            tick++
                        } ?: run { message = "当前平台暂不支持导入" }
                    },
                    variant = PcButtonVariant.OUTLINE
                )
            }
        }

        if (state.busy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                color = VerseColors.PcAccent
            )
        }

        message?.let {
            Text(it, fontSize = 11.sp, color = VerseColors.PcTextMuted, modifier = Modifier.padding(bottom = 6.dp))
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RoseLoader(modifier = Modifier.size(28.dp), size = 28.dp, color = VerseColors.PcAccent)
            }

            showBackups && state.backups.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "还没有备份。在存档列表里点「备份」即可创建。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextMuted
                )
            }

            !showBackups && state.worlds.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("该版本还没有存档", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            }

            showBackups -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(state.backups, key = { it.id }) { backup ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = VerseColors.PcBgCard,
                        border = BorderStroke(1.dp, VerseColors.PcBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = VerseColors.PcTextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                MarqueeText(
                                    text = backup.timeText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = listOf(backup.worldName, backup.sizeText)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    fontSize = 10.sp,
                                    color = VerseColors.PcTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            RowAction("恢复") { pendingRestore = backup }
                            IconButton(onClick = { pendingDeleteBackup = backup }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除备份",
                                    tint = VerseColors.PcOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(state.worlds, key = { it.id }) { world ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = VerseColors.PcBgCard,
                        border = BorderStroke(1.dp, VerseColors.PcBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (worldIcon != null) {
                                worldIcon(world)
                            } else {
                                Icon(
                                    Icons.Outlined.Public,
                                    contentDescription = null,
                                    tint = VerseColors.PcTextMuted,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                MarqueeText(text = world.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = listOf(world.sizeText, world.lastPlayedText)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    fontSize = 10.sp,
                                    color = VerseColors.PcTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            RowAction("备份") {
                                service?.backupWorld(versionId, world.id) { _, text ->
                                    message = text
                                    tick++
                                }
                            }
                            RowAction("导出") {
                                service?.exportWorld(versionId, world.id) { _, text ->
                                    message = text
                                    tick++
                                }
                            }
                            RowAction("改名") { pendingRename = world }
                            IconButton(onClick = { pendingDeleteWorld = world }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除存档",
                                    tint = VerseColors.PcOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRename?.let { world ->
        var text by remember(world.id) { mutableStateOf(world.name) }
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            containerColor = VerseColors.PcBgSecondary,
            title = { Text("重命名存档", color = VerseColors.PcTextPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("存档名") },
                    colors = pcTextFieldColors()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank() && text != world.name,
                    onClick = {
                        pendingRename = null
                        service?.renameWorld(versionId, world.id, text.trim()) { _, msg ->
                            message = msg
                            tick++
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { pendingRename = null }) { Text("取消") } }
        )
    }

    pendingDeleteWorld?.let { world ->
        ConfirmActionDialog(
            title = "删除存档",
            message = "将永久删除「${world.name}」及其全部数据，该操作不可撤销。建议先备份。",
            confirmText = "删除",
            onConfirm = {
                pendingDeleteWorld = null
                service?.deleteWorld(versionId, world.id) { _, msg ->
                    message = msg
                    tick++
                }
            },
            onDismiss = { pendingDeleteWorld = null }
        )
    }

    pendingRestore?.let { backup ->
        ConfirmActionDialog(
            title = "恢复备份",
            message = "将用 ${backup.timeText} 的备份覆盖「${backup.worldName}」的当前进度，" +
                "当前进度会丢失。确定继续？",
            confirmText = "覆盖恢复",
            onConfirm = {
                pendingRestore = null
                service?.restoreBackup(versionId, backup.id) { _, msg ->
                    message = msg
                    tick++
                }
            },
            onDismiss = { pendingRestore = null }
        )
    }

    pendingDeleteBackup?.let { backup ->
        ConfirmActionDialog(
            title = "删除备份",
            message = "删除 ${backup.timeText} 的备份？存档本体不受影响。",
            confirmText = "删除",
            onConfirm = {
                pendingDeleteBackup = null
                service?.deleteBackup(versionId, backup.id) { _, msg ->
                    message = msg
                    tick++
                }
            },
            onDismiss = { pendingDeleteBackup = null }
        )
    }
}

@Composable
private fun RowAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = VerseColors.PcAccent,
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .clickableNoRipple(onClick)
    )
}

@Composable
private fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VerseColors.PcBgSecondary,
        title = { Text(title, color = VerseColors.PcTextPrimary) },
        text = { Text(message, fontSize = 13.sp, color = VerseColors.PcTextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText, color = VerseColors.PcRed) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = VerseColors.PcTextSecondary) }
        }
    )
}
