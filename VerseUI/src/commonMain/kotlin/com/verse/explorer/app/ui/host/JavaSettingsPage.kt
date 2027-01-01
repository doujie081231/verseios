package com.verse.explorer.app.ui.host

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * Java 管理页（与安卓原版同一套布局与文案）：
 * 已安装运行时列表（8/17/21/25，可单独安装或一键装齐）+ JVM 参数配置（GC、参数预览、自定义参数）。
 *
 * 数据与能力全部来自 [VerseJavaProvider]：安卓可下载/导入 JRE，
 * iOS 运行时随包内置，[VerseJavaService.supportsInstall] 为 false 时不显示安装/导入入口。
 */
@Composable
fun VerseJavaSettingsPage(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val service = VerseJavaProvider.service
    val builds = remember(service) { service?.builds().orEmpty() }
    var runtimes by remember(service) { mutableStateOf(service?.installedRuntimes().orEmpty()) }
    var selectedVersion by remember(service) { mutableStateOf(service?.selectedVersion().orEmpty()) }
    var selectedGc by remember(service) { mutableStateOf(service?.gcType() ?: "G1GC") }
    var customArgs by remember(service) { mutableStateOf(service?.customJvmArgs().orEmpty()) }
    var installingVersion by remember { mutableStateOf<String?>(null) }
    var installProgress by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var batchInstalling by remember { mutableStateOf(false) }

    fun reload() {
        service?.refresh()
        runtimes = service?.installedRuntimes().orEmpty()
        selectedVersion = service?.selectedVersion().orEmpty()
    }

    val gcOptions = remember(selectedVersion, service) {
        service?.gcOptions(selectedVersion).orEmpty().ifEmpty { listOf(selectedGc) }
    }
    val argsPreview = remember(selectedVersion, selectedGc, service) {
        service?.jvmArgsPreview(selectedVersion, selectedGc).orEmpty()
    }

    /** 逐个装齐缺失的大版本（原版「一键安装所有」） */
    fun installAll(buildsToInstall: List<VerseJavaBuildUi>) {
        if (batchInstalling) return
        val missing = buildsToInstall.filter { b -> runtimes.none { it.version == b.version.toIntOrNull() } }
        if (missing.isEmpty()) {
            installProgress = "全部已安装"
            return
        }
        batchInstalling = true
        var added = 0
        fun next(index: Int) {
            if (index >= missing.size) {
                batchInstalling = false
                installingVersion = null
                installProgress = if (added > 0) "全部安装完成 (新增 $added 个)" else "全部已安装"
                reload()
                return
            }
            val build = missing[index]
            installingVersion = build.version
            installProgress = "正在安装 Java ${build.version}..."
            service?.install(
                build.version,
                onProgress = { installProgress = it },
                onResult = { ok, error ->
                    if (ok) added++ else if (error != null) installProgress = error
                    next(index + 1)
                }
            )
        }
        next(0)
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = VerseColors.PcTextPrimary
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    PageHeader(
                        title = "Java 管理",
                        modifier = Modifier.weight(1f),
                        actions = {
                            if (service?.supportsImport() == true) {
                                PcButton(
                                    text = if (importing) "导入中..." else "导入",
                                    onClick = {
                                        if (importing) return@PcButton
                                        importing = true
                                        installProgress = "正在导入 Java..."
                                        service.importRuntime(
                                            onProgress = { installProgress = it },
                                            onResult = { ok, error ->
                                                importing = false
                                                installProgress = if (ok) "导入完成" else (error ?: "导入失败")
                                                reload()
                                            }
                                        )
                                    },
                                    variant = PcButtonVariant.GHOST,
                                    icon = Icons.Outlined.UploadFile,
                                    enabled = !importing
                                )
                            }
                            PcButton(
                                text = "刷新",
                                onClick = { reload() },
                                variant = PcButtonVariant.GHOST,
                                icon = Icons.Outlined.Refresh
                            )
                            if (service?.supportsInstall() == true &&
                                runtimes.distinctBy { it.version }.size < builds.size
                            ) {
                                PcButton(
                                    text = "一键安装所有",
                                    onClick = { installAll(builds) },
                                    variant = PcButtonVariant.PRIMARY,
                                    icon = Icons.Filled.Download,
                                    enabled = !batchInstalling
                                )
                            }
                        }
                    )
                }
            }

            item { JavaSectionTitle("已安装的 Java 运行时") }

            item {
                val installedCount = runtimes.distinctBy { it.version }.size
                Text(
                    text = "已安装 $installedCount/${builds.size} · 当前默认: Java $selectedVersion",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextSecondary,
                    fontSize = 12.sp
                )
            }

            item {
                PcCard(modifier = Modifier.fillMaxWidth()) {
                    builds.forEachIndexed { index, build ->
                        val verNum = build.version.toIntOrNull() ?: 0
                        val runtime = runtimes.firstOrNull { it.version == verNum }
                        JavaVersionRow(
                            build = build,
                            runtime = runtime,
                            isDefault = selectedVersion == build.version,
                            isInstalling = installingVersion == build.version,
                            installProgress = installProgress,
                            canInstall = service?.supportsInstall() == true,
                            onInstall = {
                                if (installingVersion != null) return@JavaVersionRow
                                installingVersion = build.version
                                installProgress = "正在安装..."
                                service?.install(
                                    build.version,
                                    onProgress = { installProgress = it },
                                    onResult = { ok, error ->
                                        installingVersion = null
                                        installProgress = if (ok) "" else (error ?: "安装失败")
                                        if (ok) {
                                            service.setSelectedVersion(build.version)
                                            selectedVersion = build.version
                                            reload()
                                        }
                                    }
                                )
                            },
                            onSelectDefault = {
                                service?.setSelectedVersion(build.version)
                                selectedVersion = build.version
                            }
                        )
                        if (index < builds.size - 1) {
                            HorizontalDivider(
                                color = VerseColors.PcBorder,
                                thickness = 1.dp,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(4.dp)) }

            item { JavaSectionTitle("JVM 参数配置 (Java $selectedVersion)") }

            item {
                PcCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "垃圾回收器 (GC)",
                        style = MaterialTheme.typography.labelMedium,
                        color = VerseColors.PcTextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        gcOptions.forEach { gc ->
                            val selected = selectedGc == gc
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) VerseColors.PcGreen.copy(alpha = 0.12f)
                                else VerseColors.PcBgCard,
                                modifier = Modifier.clickable {
                                    selectedGc = gc
                                    service?.setGcType(gc)
                                }
                            ) {
                                Text(
                                    text = gcLabel(gc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) VerseColors.PcGreen else VerseColors.PcTextSecondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "JVM 参数预览",
                        style = MaterialTheme.typography.labelMedium,
                        color = VerseColors.PcTextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = VerseColors.PcBgTertiary) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (argsPreview.isEmpty()) {
                                Text(
                                    text = "当前平台未提供参数预览",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VerseColors.PcTextMuted,
                                    fontSize = 11.sp
                                )
                            } else {
                                argsPreview.forEach { arg ->
                                    Text(
                                        text = arg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (arg.startsWith("-X")) VerseColors.PcGreen.copy(alpha = 0.8f)
                                        else VerseColors.PcTextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = "自定义 JVM 参数",
                        style = MaterialTheme.typography.labelMedium,
                        color = VerseColors.PcTextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = customArgs,
                        onValueChange = {
                            customArgs = it
                            service?.setCustomJvmArgs(it)
                        },
                        placeholder = {
                            Text(
                                "-XX:+AggressiveOpts -Dcustom.prop=value",
                                color = VerseColors.PcTextMuted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VerseColors.PcAccent.copy(alpha = 0.3f),
                            unfocusedBorderColor = VerseColors.PcBorder,
                            focusedContainerColor = VerseColors.PcBgTertiary,
                            unfocusedContainerColor = VerseColors.PcBgTertiary,
                            focusedTextColor = VerseColors.PcTextPrimary,
                            unfocusedTextColor = VerseColors.PcTextPrimary,
                            cursorColor = VerseColors.PcAccent
                        ),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        )
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PcButton(
                            text = "清空",
                            onClick = {
                                customArgs = ""
                                service?.setCustomJvmArgs("")
                            },
                            variant = PcButtonVariant.OUTLINE,
                            modifier = Modifier.weight(1f)
                        )
                        PcButton(
                            text = "恢复默认",
                            onClick = {
                                selectedGc = "G1GC"
                                customArgs = ""
                                service?.setGcType("G1GC")
                                service?.setCustomJvmArgs("")
                            },
                            variant = PcButtonVariant.PRIMARY,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

/** 大版本行：图标 + 名称/支持区间/路径 + 已安装徽章或安装按钮 */
@Composable
private fun JavaVersionRow(
    build: VerseJavaBuildUi,
    runtime: VerseJavaRuntimeUi?,
    isDefault: Boolean,
    isInstalling: Boolean,
    installProgress: String,
    canInstall: Boolean,
    onInstall: () -> Unit,
    onSelectDefault: () -> Unit
) {
    val installed = runtime != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        if (installed) listOf(VerseColors.PcAccent, VerseColors.PcAccent.copy(alpha = 0.6f))
                        else listOf(VerseColors.PcOrange, VerseColors.PcOrange.copy(alpha = 0.6f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isInstalling) {
                RoseLoader(modifier = Modifier.size(18.dp), size = 18.dp, color = Color.White)
            } else {
                Icon(Icons.Filled.Code, null, Modifier.size(20.dp), Color.White)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = build.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                if (isDefault && installed) {
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(4.dp), color = VerseColors.PcAccent.copy(alpha = 0.12f)) {
                        Text(
                            text = "默认",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerseColors.PcAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = "支持: ${build.mcVersions}",
                style = MaterialTheme.typography.labelSmall,
                color = VerseColors.PcTextSecondary,
                fontSize = 11.sp
            )
            if (installed && runtime.path.isNotBlank()) {
                Text(
                    text = runtime.path.let { if (it.length > 30) "...${it.takeLast(30)}" else it },
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isInstalling) {
                Text(
                    text = installProgress,
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcOrange,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }

        if (installed) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (isDefault) VerseColors.PcGreen.copy(alpha = 0.1f)
                else VerseColors.PcBgTertiary,
                modifier = if (isDefault) Modifier else Modifier.clickable { onSelectDefault() }
            ) {
                Text(
                    text = if (isDefault) "已安装" else "设为默认",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDefault) VerseColors.PcGreen else VerseColors.PcTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else if (canInstall) {
            FilledTonalButton(
                onClick = onInstall,
                enabled = !isInstalling,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = VerseColors.PcOrange.copy(alpha = 0.12f),
                    contentColor = VerseColors.PcOrange,
                    disabledContainerColor = VerseColors.PcBgCard,
                    disabledContentColor = VerseColors.PcTextMuted
                )
            ) {
                if (isInstalling) {
                    RoseLoader(modifier = Modifier.size(12.dp), size = 12.dp, color = VerseColors.PcOrange)
                } else {
                    Icon(Icons.Filled.Download, null, Modifier.size(12.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isInstalling) "安装中" else "安装",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
            }
        } else {
            Surface(shape = RoundedCornerShape(4.dp), color = VerseColors.PcBgTertiary) {
                Text(
                    text = "未安装",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun JavaSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = VerseColors.PcTextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    )
}

/** GC 名称 → 原版展示文案 */
private fun gcLabel(gc: String): String = when (gc) {
    "Shenandoah" -> "Shenandoah (低延迟)"
    "ZGC" -> "ZGC (大内存)"
    "SerialGC" -> "Serial (单线程)"
    "ParallelGC" -> "Parallel (多线程)"
    else -> "G1GC (默认)"
}
