package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.MarqueeText
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.pcTextFieldColors
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 模组管理页：列表（搜索 / 启停 / 删除 / 详情回滚）+ 导入 + 冲突检查 + 更新检查与批量更新。
 * 图标由平台以插槽注入（共享层不做位图解码）。
 */
@Composable
fun InstalledModsPage(
    versionId: String,
    modifier: Modifier = Modifier,
    modIcon: (@Composable (VerseModItemUi) -> Unit)? = null
) {
    val service = VerseModsProvider.service
    var query by remember { mutableStateOf("") }
    var state by remember(versionId) { mutableStateOf(VerseModsUi(loading = true)) }
    var tick by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<VerseModItemUi?>(null) }
    var infoMod by remember { mutableStateOf<VerseModDetailUi?>(null) }
    var infoModFileName by remember { mutableStateOf("") }
    var conflictResult by remember { mutableStateOf<VerseModConflictResultUi?>(null) }
    var updateResult by remember { mutableStateOf<VerseModUpdateResultUi?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    var applied by remember { mutableIntStateOf(0) }

    DisposableEffect(versionId, query, tick) {
        val cancel = service?.observe(versionId, query) { state = it } ?: {}
        service?.refresh(versionId)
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
                text = "已安装 ${state.mods.size} 个模组",
                style = MaterialTheme.typography.labelMedium,
                color = VerseColors.PcTextMuted
            )
            PcButton(
                text = "导入模组",
                onClick = {
                    service?.importMods(versionId) { _, text ->
                        message = text
                        tick++
                    } ?: run { message = "当前平台暂不支持导入" }
                },
                variant = PcButtonVariant.OUTLINE,
                icon = Icons.Outlined.Add
            )
            PcButton(
                text = when {
                    applying -> "正在替换文件…"
                    checking -> "检查中…"
                    else -> "检查冲突"
                },
                onClick = {
                    if (checking || applying) return@PcButton
                    checking = true
                    service?.checkConflicts(versionId) {
                        checking = false
                        conflictResult = it
                    } ?: run { checking = false }
                },
                enabled = !checking && !applying,
                variant = PcButtonVariant.OUTLINE
            )
            PcButton(
                text = "检查更新",
                onClick = {
                    if (checking || applying) return@PcButton
                    checking = true
                    service?.checkUpdates(versionId) { result, error ->
                        checking = false
                        if (result != null) {
                            updateResult = result
                        } else {
                            message = error ?: "检查更新失败"
                        }
                    } ?: run { checking = false }
                },
                enabled = !checking && !applying,
                variant = PcButtonVariant.OUTLINE
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索模组名称或文件名", fontSize = 12.sp) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            colors = pcTextFieldColors()
        )

        message?.let {
            Text(it, fontSize = 11.sp, color = VerseColors.PcTextMuted, modifier = Modifier.padding(bottom = 6.dp))
        }

        if (applying) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                color = VerseColors.PcAccent
            )
            Text(
                "更新中 $applied/${updateResult?.updates?.size ?: 0}",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                RoseLoader(modifier = Modifier.size(32.dp), size = 32.dp, color = VerseColors.PcAccent)
            }

            state.error != null && state.mods.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = VerseColors.PcTextMuted,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(state.error ?: "加载失败", fontSize = 13.sp, color = VerseColors.PcTextMuted)
                    PcButton(
                        text = "重试",
                        onClick = { tick++ },
                        variant = PcButtonVariant.OUTLINE
                    )
                }
            }

            state.mods.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = VerseColors.PcTextMuted,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        if (query.isBlank()) "此版本尚未安装模组" else "没有匹配「$query」的模组",
                        fontSize = 13.sp,
                        color = VerseColors.PcTextMuted
                    )
                    if (query.isBlank()) {
                        Text(
                            "点击右上角「导入模组」，或前往资源页下载",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextMuted
                        )
                    }
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(state.mods, key = { it.fileName }) { mod ->
                    ModRow(
                        mod = mod,
                        modIcon = modIcon,
                        onToggle = { enabled ->
                            service?.setEnabled(versionId, mod.fileName, enabled) { _, text ->
                                message = text
                                tick++
                            }
                        },
                        onDelete = { pendingDelete = mod },
                        onClick = {
                            infoModFileName = mod.fileName
                            infoMod = service?.detail(versionId, mod.fileName)
                        }
                    )
                }
            }
        }
    }

    pendingDelete?.let { mod ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = VerseColors.PcBgCard,
            title = { Text("删除模组", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确定删除「${mod.displayName.ifBlank { mod.fileName }}」吗？该文件将从模组目录中移除。",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    service?.deleteMod(versionId, mod.fileName) { _, text ->
                        message = text
                        tick++
                    }
                }) { Text("删除", color = VerseColors.PcOrange) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            }
        )
    }

    infoMod?.let { detail ->
        AlertDialog(
            onDismissRequest = { infoMod = null },
            containerColor = VerseColors.PcBgCard,
            title = {
                Column {
                    Text(
                        detail.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = VerseColors.PcTextPrimary
                    )
                    if (detail.subtitle.isNotBlank()) {
                        Text(detail.subtitle, fontSize = 11.sp, color = VerseColors.PcAccent)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    detail.rows.forEach { (key, value) -> ModInfoRow(key, value) }
                    if (detail.oldFiles.isNotEmpty()) {
                        Text(
                            "旧版本（${detail.oldFiles.size}）",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary
                        )
                        detail.oldFiles.forEach { old ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    old,
                                    fontSize = 11.sp,
                                    color = VerseColors.PcTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "回滚到此版本",
                                    fontSize = 11.sp,
                                    color = VerseColors.PcAccent,
                                    modifier = Modifier
                                        .clickable {
                                            service?.rollback(versionId, infoModFileName, old) { _, text ->
                                                message = text
                                                infoMod = null
                                                tick++
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoMod = null }) { Text("关闭") }
            }
        )
    }

    conflictResult?.let { result ->
        AlertDialog(
            onDismissRequest = { conflictResult = null },
            containerColor = VerseColors.PcBgCard,
            title = {
                Text(
                    if (result.hasConflict) "发现 ${result.conflicts.size} 个问题" else "未发现冲突",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                // 问题条数可能很多，弹窗正文必须能滚动
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!result.hasConflict) {
                        Text(
                            "${result.modCount} 个模组的 modid 唯一、必需前置齐全",
                            fontSize = 12.sp,
                            color = VerseColors.PcTextSecondary
                        )
                    } else {
                        result.conflicts.forEach { conflict ->
                            Text(
                                "· ${conflict.kind}：${conflict.detail}",
                                fontSize = 12.sp,
                                color = VerseColors.PcOrange
                            )
                            Text(
                                "  ${conflict.files.joinToString(", ")}",
                                fontSize = 10.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { conflictResult = null }) { Text("知道了") }
            }
        )
    }

    updateResult?.let { result ->
        AlertDialog(
            onDismissRequest = { if (!applying) updateResult = null },
            containerColor = VerseColors.PcBgCard,
            title = {
                Text(
                    if (result.updates.isEmpty()) "已是最新" else "${result.updates.size} 个模组可更新",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    result.updates.forEach { update ->
                        Text(
                            "${update.name}：${update.currentVersion} → ${update.newVersion}",
                            fontSize = 12.sp,
                            color = VerseColors.PcAccent
                        )
                    }
                    if (result.updates.isEmpty()) {
                        Text(
                            "本地模组在当前游戏版本下均为最新",
                            fontSize = 12.sp,
                            color = VerseColors.PcTextSecondary
                        )
                    }
                    if (result.unknownCount > 0) {
                        Text(
                            "${result.unknownCount} 个模组在 Modrinth 上查不到（CurseForge 来源或手动放入），未参与检查",
                            fontSize = 10.sp,
                            color = VerseColors.PcTextMuted
                        )
                    }
                }
            },
            confirmButton = {
                if (result.updates.isEmpty()) {
                    TextButton(onClick = { updateResult = null }) { Text("知道了") }
                } else {
                    TextButton(
                        enabled = !applying,
                        onClick = {
                            applying = true
                            applied = 0
                            service?.applyUpdates(
                                versionId = versionId,
                                names = result.updates.map { it.name },
                                onProgress = { done, _ -> applied = done }
                            ) { _, text ->
                                applying = false
                                message = text
                                updateResult = null
                                tick++
                            } ?: run { applying = false }
                        }
                    ) { Text(if (applying) "更新中…" else "全部更新") }
                }
            },
            dismissButton = {
                if (result.updates.isNotEmpty() && !applying) {
                    TextButton(onClick = { updateResult = null }) { Text("稍后") }
                }
            }
        )
    }
}

@Composable
private fun ModRow(
    mod: VerseModItemUi,
    modIcon: (@Composable (VerseModItemUi) -> Unit)?,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (modIcon != null) {
                modIcon(mod)
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(VerseColors.PcBgTertiary, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = VerseColors.PcTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = mod.displayName.ifBlank { mod.fileName },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (mod.enabled) VerseColors.PcTextPrimary else VerseColors.PcTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (mod.loaderHint.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = VerseColors.PcTextMuted.copy(alpha = 0.3f)
                        ) {
                            Text(
                                mod.loaderHint,
                                fontSize = 10.sp,
                                color = VerseColors.PcTextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (mod.version.isNotBlank()) {
                        Text(mod.version, fontSize = 11.sp, color = VerseColors.PcTextMuted)
                        Spacer(Modifier.width(8.dp))
                        Text("·", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (mod.authors.isNotBlank()) {
                        Text(
                            mod.authors,
                            fontSize = 11.sp,
                            color = VerseColors.PcTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (mod.enabled) "已启用" else "已禁用",
                        fontSize = 11.sp,
                        color = if (mod.enabled) VerseColors.PcTextMuted else VerseColors.PcOrange
                    )
                }
                if (mod.description.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        mod.description,
                        fontSize = 11.sp,
                        color = VerseColors.PcTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = mod.enabled,
                onCheckedChange = onToggle,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = VerseColors.PcAccent,
                    uncheckedThumbColor = VerseColors.PcTextSecondary,
                    uncheckedTrackColor = VerseColors.PcBgTertiary
                ),
                modifier = Modifier.scale(0.72f)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "删除",
                    tint = VerseColors.PcTextMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun ModInfoRow(key: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(key, fontSize = 12.sp, color = VerseColors.PcTextMuted, modifier = Modifier.width(72.dp))
        Text(value, fontSize = 12.sp, color = VerseColors.PcTextPrimary, modifier = Modifier.weight(1f))
    }
}

/**
 * 加载器安装页：当前版本信息 + 加载器选择 + 该加载器可用版本列表 + 安装进度。
 * 安装会在基础版本上新建一个加载器版本，原版本与存档不受影响。
 */
@Composable
fun LoaderInstallPage(versionId: String, modifier: Modifier = Modifier) {
    val service = VerseLoaderInstallProvider.service
    val current = remember(versionId) { service?.current(versionId) ?: VerseLoaderCurrentUi() }
    val loaders = remember { service?.loaders() ?: emptyList() }
    var selectedLoader by remember { mutableStateOf("") }
    var versionsState by remember { mutableStateOf(VerseLoaderVersionsUi()) }
    var selectedVersion by remember { mutableStateOf("") }
    var installing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var progressValue by remember { mutableStateOf(0f) }
    var resultText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(versionId, selectedLoader) {
        if (selectedLoader.isBlank()) return@DisposableEffect onDispose { }
        val cancel = service?.observeVersions(versionId, selectedLoader) { state ->
            versionsState = state
            selectedVersion = state.selected
        } ?: {}
        onDispose { cancel() }
    }

    val targetId = remember(selectedLoader, selectedVersion) {
        if (selectedLoader.isBlank() || selectedVersion.isBlank()) {
            ""
        } else {
            service?.targetVersionId(versionId, selectedLoader, selectedVersion).orEmpty()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PcCard(title = "当前版本") {
            Text("版本：${current.versionId.ifBlank { versionId }}", fontSize = 12.sp, color = VerseColors.PcTextPrimary)
            Text(
                "基础版本：${current.baseVersionId} · 已装加载器：${current.installedLoaderLabel}",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            Text(
                "安装会在基础版本上新建一个加载器版本，原版本与存档不受影响。",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }

        Spacer(Modifier.height(10.dp))

        PcCard(title = "选择加载器") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                loaders.forEach { loader ->
                    Surface(
                        modifier = Modifier.clickable(enabled = !installing) { selectedLoader = loader.id },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedLoader == loader.id) {
                            VerseColors.PcAccent.copy(alpha = 0.18f)
                        } else {
                            VerseColors.PcBgCard
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selectedLoader == loader.id) VerseColors.PcAccent else VerseColors.PcBorder
                        )
                    ) {
                        Text(
                            loader.label,
                            fontSize = 12.sp,
                            color = if (selectedLoader == loader.id) {
                                VerseColors.PcAccent
                            } else {
                                VerseColors.PcTextSecondary
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Cleanroom 仅支持识别，暂不提供自动安装。",
                fontSize = 10.sp,
                color = VerseColors.PcTextMuted
            )
        }

        Spacer(Modifier.height(10.dp))

        if (installing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                color = VerseColors.PcAccent
            )
            Text(progressText, fontSize = 11.sp, color = VerseColors.PcTextMuted)
            Spacer(Modifier.height(8.dp))
        }

        resultText?.let {
            Text(
                it,
                fontSize = 12.sp,
                color = if (it.startsWith("安装失败")) VerseColors.PcOrange else VerseColors.PcAccent
            )
            Spacer(Modifier.height(8.dp))
        }

        when {
            selectedLoader.isBlank() -> Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("请选择要安装的加载器", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            }

            versionsState.loading -> Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                RoseLoader(modifier = Modifier.size(28.dp), size = 28.dp, color = VerseColors.PcAccent)
            }

            versionsState.error != null -> Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(versionsState.error ?: "", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            }

            else -> {
                Text(
                    "可选版本（${versionsState.versions.size}）",
                    modifier = Modifier.padding(bottom = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = VerseColors.PcTextMuted
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(versionsState.versions, key = { it.id }) { version ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !installing) { selectedVersion = version.id },
                            shape = RoundedCornerShape(8.dp),
                            color = VerseColors.PcBgCard,
                            border = BorderStroke(
                                1.dp,
                                if (selectedVersion == version.id) VerseColors.PcAccent else VerseColors.PcBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MarqueeText(
                                    text = version.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selectedVersion == version.id) {
                                    Text("已选择", fontSize = 11.sp, color = VerseColors.PcAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        PcButton(
            modifier = Modifier.fillMaxWidth(),
            text = if (targetId.isNotBlank()) "安装为新版本 $targetId" else "请选择加载器与版本",
            onClick = {
                if (targetId.isBlank() || installing) return@PcButton
                resultText = null
                progressText = "准备安装…"
                progressValue = 0f
                installing = true
                service?.install(
                    versionId = versionId,
                    loaderId = selectedLoader,
                    loaderVersion = selectedVersion,
                    onStage = { text, value ->
                        progressText = text
                        progressValue = value.coerceIn(0f, 1f)
                    }
                ) { ok, text ->
                    installing = false
                    if (ok) {
                        progressValue = 1f
                        resultText = text
                    } else {
                        resultText = text ?: "安装失败"
                    }
                } ?: run { installing = false }
            },
            enabled = !installing && targetId.isNotBlank(),
            variant = PcButtonVariant.PRIMARY
        )
    }
}
